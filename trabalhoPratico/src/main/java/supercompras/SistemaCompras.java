package supercompras;

import java.math.BigDecimal;
import java.util.*;
import java.util.logging.Logger;

/**
 * Compras coletivas de supermercado.
 * (código legado: funciona "na maioria dos casos")
 */
public class SistemaCompras {
    private static final Logger LOGGER = Logger.getLogger(SistemaCompras.class.getName());
    private static final BigDecimal PRECO_MINIMO = new BigDecimal("0.01");

    public List<Mercado> mercados;
    public PedidoRepositorio repo;
    public Map<String, Map<String, Integer>> listas = new LinkedHashMap<>();
    static int contador = 0;

    public SistemaCompras(List<Mercado> mercados, PedidoRepositorio repo) {
        this.mercados = mercados;
        this.repo = repo;
    }

    // recebe a lista de um comprador
    public void receberLista(String compradorId, Map<String, Integer> itens) {
        ValidadorEntrada.validarComprador(compradorId);
        Map<String, Integer> lista = ValidadorEntrada.validarLista(itens);
        if (listas.containsKey(compradorId)) {
            throw ValidadorEntrada.rejeitar("comprador ja enviou uma lista nesta rodada",
                    "comprador ja enviou uma lista nesta rodada");
        }
        listas.put(compradorId, lista);
    }

    // fecha a rodada: cota, compra e divide
    public ResultadoRodada fecharRodada() {
        if (listas.isEmpty()) {
            throw new IllegalStateException("Nenhuma lista registrada no sistema de compras.");
        }
        contador++;
        Map<String, Integer> lote = montarLote();
        Cotacao comprada = selecionarCompraComFailover(lote);
        return encerrarRodadaComSucesso(lote, comprada);
    }

    /** RN-08: obtém cotações válidas ordenadas e realiza a compra com fail-over. */
    private Cotacao selecionarCompraComFailover(Map<String, Integer> lote) {
        List<Cotacao> cotacoes = cotacoesValidasOrdenadas(lote);
        if (cotacoes.isEmpty()) {
            throw new SemCotacaoValidaException("nenhuma cotacao valida");
        }
        Cotacao comprada = tentarComprasEmOrdem(lote, cotacoes);
        if (comprada == null) {
            throw new CompraNaoRealizadaException("nenhuma compra realizada");
        }
        return comprada;
    }

    private List<Cotacao> cotacoesValidasOrdenadas(Map<String, Integer> lote) {
        List<Cotacao> validas = new ArrayList<>();
        for (Mercado m : mercados) {
            Cotacao cotacao = cotarMercado(m, lote);
            if (cotacao != null) {
                validas.add(cotacao);
            }
        }
        Collections.sort(validas);
        return validas;
    }

    /**
     * RN-08: tenta comprar na ordem da menor para a maior cotação.
     * RuntimeException / protocolo inválido → próximo; Error propaga.
     */
    private Cotacao tentarComprasEmOrdem(Map<String, Integer> lote, List<Cotacao> cotacoesValidas) {
        for (Cotacao cotacao : cotacoesValidas) {
            try {
                String protocolo = cotacao.mercado().comprar(lote, cotacao.precos());
                if (protocoloValido(protocolo)) {
                    return cotacao.comProtocolo(protocolo);
                }
            } catch (MercadoIndisponivelException | RuntimeException e) {
                // fail-over: tenta a próxima cotação válida
            }
        }
        return null;
    }

    private static boolean protocoloValido(String protocolo) {
        return protocolo != null && !protocolo.isBlank();
    }

    private ResultadoRodada encerrarRodadaComSucesso(Map<String, Integer> lote, Cotacao comprada) {
        List<String> compradores = compradoresOrdenados();
        Fracionamento fracionamento = fracionar(lote, comprada.precos(), comprada.frete(), compradores);

        ResultadoRodada r = new ResultadoRodada();
        r.mercadoVencedor = comprada.nome();
        r.protocolo = comprada.protocolo();
        r.totalLote = fracionamento.totalLote();
        PersistenciaException erroDuranteSalvamento = null;
        for (String c : compradores) {
            Pedido p = montarPedido(c, comprada.protocolo(), comprada.nome(), fracionamento);
            r.pedidos.add(p);
            try {
                repo.salvar(p);
            } catch (PersistenciaException pe) {
                if (erroDuranteSalvamento == null) {
                    erroDuranteSalvamento = new PersistenciaException(
                            "falha ao salvar pedidos da compra confirmada: protocolo "
                                    + comprada.protocolo() + ", mercado " + comprada.nome(),
                            pe);
                } else {
                    erroDuranteSalvamento.addSuppressed(pe);
                }
            }
        }
        listas.clear();

        if (erroDuranteSalvamento != null) {
            throw erroDuranteSalvamento;
        }
        return r;
    }

    private List<String> compradoresOrdenados() {
        List<String> compradores = new ArrayList<>(listas.keySet());
        Collections.sort(compradores);
        return compradores;
    }

    /** RN-07: valores por SKU e frete pelo método do maior resto. */
    private Fracionamento fracionar(
            Map<String, Integer> lote,
            Map<String, BigDecimal> precos,
            BigDecimal freteLote,
            List<String> compradores) {
        Map<String, Map<String, BigDecimal>> valoresPorComprador = new LinkedHashMap<>();
        for (String c : compradores) {
            valoresPorComprador.put(c, new HashMap<>());
        }
        BigDecimal totalItensLote = BigDecimal.ZERO;
        for (String sku : lote.keySet()) {
            long linhaCentavos = Moeda.paraCentavos(
                    Moeda.escala(precos.get(sku).multiply(BigDecimal.valueOf(lote.get(sku)))));
            totalItensLote = totalItensLote.add(Moeda.deCentavos(linhaCentavos));
            Map<String, Long> pesos = pesosPorQuantidadeDoSku(compradores, sku);
            Map<String, Long> partes = repartirMaiorResto(linhaCentavos, pesos);
            for (String c : compradores) {
                if (listas.get(c).containsKey(sku)) {
                    valoresPorComprador.get(c).put(sku, Moeda.deCentavos(partes.get(c)));
                }
            }
        }

        Map<String, BigDecimal> subtotais = new LinkedHashMap<>();
        Map<String, Long> pesosFrete = new LinkedHashMap<>();
        for (String c : compradores) {
            BigDecimal sub = BigDecimal.ZERO;
            for (BigDecimal v : valoresPorComprador.get(c).values()) {
                sub = sub.add(v);
            }
            sub = Moeda.escala(sub);
            subtotais.put(c, sub);
            pesosFrete.put(c, Moeda.paraCentavos(sub));
        }
        long freteCentavos = Moeda.paraCentavos(Moeda.escala(freteLote));
        Map<String, Long> fretesCentavos = repartirMaiorResto(freteCentavos, pesosFrete);
        Map<String, BigDecimal> fretes = new LinkedHashMap<>();
        for (String c : compradores) {
            fretes.put(c, Moeda.deCentavos(fretesCentavos.get(c)));
        }
        BigDecimal totalLote = Moeda.escala(totalItensLote.add(Moeda.deCentavos(freteCentavos)));
        return new Fracionamento(valoresPorComprador, subtotais, fretes, totalLote);
    }

    private Map<String, Long> pesosPorQuantidadeDoSku(List<String> compradores, String sku) {
        Map<String, Long> pesos = new LinkedHashMap<>();
        for (String c : compradores) {
            Integer q = listas.get(c).get(sku);
            pesos.put(c, q == null ? 0L : q.longValue());
        }
        return pesos;
    }

    private Pedido montarPedido(
            String compradorId, String protocolo, String mercado, Fracionamento fracionamento) {
        Pedido p = new Pedido();
        p.setId(protocolo + "-" + compradorId);
        p.setCompradorId(compradorId);
        p.setMercado(mercado);
        p.setProtocolo(protocolo);
        p.setItens(listas.get(compradorId));
        p.setValoresPorSku(fracionamento.valoresPorComprador().get(compradorId));
        BigDecimal subtotal = fracionamento.subtotais().get(compradorId);
        BigDecimal frete = fracionamento.fretes().get(compradorId);
        p.setSubtotal(subtotal);
        p.setFrete(frete);
        p.setTotal(Moeda.escala(subtotal.add(frete)));
        return p;
    }

    /** Reparte T centavos com pesos p_i (método do maior resto, RN-07). */
    private static Map<String, Long> repartirMaiorResto(long totalCentavos, Map<String, Long> pesos) {
        Map<String, Long> partes = new LinkedHashMap<>();
        long somaPesos = 0;
        for (Long p : pesos.values()) {
            somaPesos += p;
        }
        if (totalCentavos == 0 || somaPesos == 0) {
            for (String id : pesos.keySet()) {
                partes.put(id, 0L);
            }
            return partes;
        }
        Map<String, Long> restos = new LinkedHashMap<>();
        long somaPartes = 0;
        for (Map.Entry<String, Long> e : pesos.entrySet()) {
            long produto = totalCentavos * e.getValue();
            long parte = produto / somaPesos;
            partes.put(e.getKey(), parte);
            restos.put(e.getKey(), produto % somaPesos);
            somaPartes += parte;
        }
        long sobra = totalCentavos - somaPartes;
        List<String> ordem = new ArrayList<>(pesos.keySet());
        ordem.sort((a, b) -> {
            int cmp = Long.compare(restos.get(b), restos.get(a));
            return cmp != 0 ? cmp : a.compareTo(b);
        });
        for (int i = 0; i < sobra; i++) {
            String id = ordem.get(i);
            partes.put(id, partes.get(id) + 1);
        }
        return partes;
    }

    private Map<String, Integer> montarLote() {
        Map<String, Integer> quantidadesPorSku = new TreeMap<>();
        for (String c : listas.keySet()) {
            Map<String, Integer> l = listas.get(c);
            for (String sku : l.keySet()) {
                if (quantidadesPorSku.containsKey(sku)) {
                    quantidadesPorSku.put(sku, quantidadesPorSku.get(sku) + l.get(sku));
                } else {
                    quantidadesPorSku.put(sku, l.get(sku));
                }
            }
        }
        return Map.copyOf(quantidadesPorSku);
    }

    private Cotacao cotarMercado(Mercado mercado, Map<String, Integer> lote) {
        try {
            String nome = mercado.nome();
            if (nome == null || nome.isBlank()) {
                LOGGER.warning("Cotação desqualificada por nome de mercado inválido.");
                return null;
            }
            Map<String, BigDecimal> precosRecebidos = mercado.cotarPrecosUnitarios(lote);
            if (precosRecebidos == null) {
                LOGGER.warning("Cotação desqualificada por mapa de preços nulo.");
                return null;
            }
            Map<String, BigDecimal> precos = new HashMap<>();
            for (String sku : lote.keySet()) {
                BigDecimal preco = precosRecebidos.get(sku);
                if (preco == null || preco.compareTo(PRECO_MINIMO) < 0) {
                    LOGGER.warning("Cotação desqualificada por item do lote sem preço válido.");
                    return null;
                }
                precos.put(sku, preco);
            }
            BigDecimal frete = mercado.frete(lote);
            if (frete == null || frete.signum() < 0) {
                LOGGER.warning("Cotação desqualificada por frete inválido.");
                return null;
            }
            return new Cotacao(mercado, nome, Map.copyOf(precos), frete, calcularTotal(lote, precos, frete), null);
        } catch (MercadoIndisponivelException | RuntimeException e) {
            LOGGER.warning("Cotação desqualificada por falha na consulta ao mercado.");
            return null;
        }
    }

    /**
     * RN-05: soma, por SKU, de escala(preco x quantidade do lote) mais escala(frete).
     * O arredondamento e feito linha a linha, nao sobre a soma.
     */
    private static BigDecimal calcularTotal(
            Map<String, Integer> lote, Map<String, BigDecimal> precos, BigDecimal frete) {
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<String, Integer> linha : lote.entrySet()) {
            BigDecimal valorDaLinha = precos.get(linha.getKey()).multiply(BigDecimal.valueOf(linha.getValue()));
            total = total.add(Moeda.escala(valorDaLinha));
        }
        return total.add(Moeda.escala(frete));
    }

    private record Cotacao(
            Mercado mercado,
            String nome,
            Map<String, BigDecimal> precos,
            BigDecimal frete,
            BigDecimal total,
            String protocolo) implements Comparable<Cotacao> {

        /** RN-05: menor total vence. RN-06: em empate, menor nome (String.compareTo). */
        @Override
        public int compareTo(Cotacao outra) {
            int porTotal = total.compareTo(outra.total);
            return porTotal != 0 ? porTotal : nome.compareTo(outra.nome);
        }

        Cotacao comProtocolo(String protocoloCompra) {
            return new Cotacao(mercado, nome, precos, frete, total, protocoloCompra);
        }
    }

    private record Fracionamento(
            Map<String, Map<String, BigDecimal>> valoresPorComprador,
            Map<String, BigDecimal> subtotais,
            Map<String, BigDecimal> fretes,
            BigDecimal totalLote) {}
}
