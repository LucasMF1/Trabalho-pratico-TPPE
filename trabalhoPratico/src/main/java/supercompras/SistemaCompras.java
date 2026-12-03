package supercompras;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.logging.Logger;

/**
 * Compras coletivas de supermercado.
 * (código legado: funciona "na maioria dos casos")
 */
public class SistemaCompras {
    private static final Logger LOGGER = Logger.getLogger(SistemaCompras.class.getName());
    private static final BigDecimal PRECO_MINIMO = new BigDecimal("0.01");
    private static final int ESCALA_MONETARIA = 2;
    private static final RoundingMode MODO_ARREDONDAMENTO = RoundingMode.HALF_EVEN;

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
        System.out.println("Recebendo lista de " + compradorId + " com itens " + itens);
        if (itens == null) {
            return;
        }
        listas.put(compradorId, itens);
    }

    // fecha a rodada: cota, compra e divide
    public ResultadoRodada fecharRodada() {
        contador++;
        Map<String, Integer> lote = montarLote();
        // pede cotacao pra todo mundo
        Mercado vencedor = null;
        String nomeVencedor = null;
        Cotacao melhorCotacao = null;
        Map<String, BigDecimal> melhorPrecos = null;
        BigDecimal freteLote = null;
        for (Mercado m : mercados) {
            Cotacao cotacao = cotarMercado(m, lote);
            if (cotacao != null && (melhorCotacao == null || cotacao.compareTo(melhorCotacao) < 0)) {
                melhorCotacao = cotacao;
                vencedor = m;
                nomeVencedor = cotacao.nome();
                melhorPrecos = cotacao.precos();
                freteLote = cotacao.frete();
            }
        }
        // compra
        String protocolo = null;
        try {
            protocolo = vencedor.comprar(lote, melhorPrecos);
        } catch (Exception e) {
            e.printStackTrace();
        }
        ResultadoRodada r = new ResultadoRodada();
        r.mercadoVencedor = nomeVencedor;
        r.protocolo = protocolo;
        double totalLote = 0;
        // divide entre os compradores
        for (String c : listas.keySet()) {
            Map<String, Integer> l = listas.get(c);
            Pedido p = new Pedido();
            p.setId(protocolo + "-" + c);
            p.setCompradorId(c);
            p.setMercado(nomeVencedor);
            p.setProtocolo(protocolo);
            p.setItens(l);
            double sub = 0;
            Map<String, BigDecimal> valores = new HashMap<>();
            for (String sku : l.keySet()) {
                double v = melhorPrecos.get(sku).doubleValue() * l.get(sku);
                v = Math.round(v * 100) / 100.0;
                valores.put(sku, BigDecimal.valueOf(v));
                sub += v;
            }
            p.setValoresPorSku(valores);
            p.setSubtotal(BigDecimal.valueOf(sub));
            double f = freteLote.doubleValue() / listas.size();
            p.setFrete(BigDecimal.valueOf(Math.round(f * 100) / 100.0));
            p.setTotal(BigDecimal.valueOf(Math.round((sub + f) * 100) / 100.0));
            totalLote += sub + f;
            r.pedidos.add(p);
            repo.salvar(p);
        }
        r.totalLote = BigDecimal.valueOf(Math.round(totalLote * 100) / 100.0);
        listas.clear();
        return r;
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
            BigDecimal totalItens = BigDecimal.ZERO;
            for (String sku : lote.keySet()) {
                BigDecimal preco = precosRecebidos.get(sku);
                if (preco == null || preco.compareTo(PRECO_MINIMO) < 0) {
                    LOGGER.warning("Cotação desqualificada por item do lote sem preço válido.");
                    return null;
                }
                precos.put(sku, preco);
                totalItens = totalItens.add(arredondar(preco.multiply(BigDecimal.valueOf(lote.get(sku)))));
            }
            BigDecimal frete = mercado.frete(lote);
            if (frete == null || frete.signum() < 0) {
                LOGGER.warning("Cotação desqualificada por frete inválido.");
                return null;
            }
            BigDecimal total = totalItens.add(arredondar(frete));
            return new Cotacao(nome, Map.copyOf(precos), frete, total);
        } catch (MercadoIndisponivelException | RuntimeException e) {
            LOGGER.warning("Cotação desqualificada por falha na consulta ao mercado.");
            return null;
        }
    }

    private static BigDecimal arredondar(BigDecimal valor) {
        return valor.setScale(ESCALA_MONETARIA, MODO_ARREDONDAMENTO);
    }

    /** Ordem natural: menor total vence (RN-05); empate resolvido pelo menor nome (RN-06). */
    private record Cotacao(String nome, Map<String, BigDecimal> precos, BigDecimal frete, BigDecimal total)
            implements Comparable<Cotacao> {
        @Override
        public int compareTo(Cotacao outra) {
            int porTotal = total.compareTo(outra.total);
            return porTotal != 0 ? porTotal : nome.compareTo(outra.nome);
        }
    }
}
