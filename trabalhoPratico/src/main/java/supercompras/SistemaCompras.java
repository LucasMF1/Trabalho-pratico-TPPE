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
        double melhorTotal = 999999999;
        Map<String, BigDecimal> melhorPrecos = null;
        BigDecimal freteLote = null;
        for (Mercado m : mercados) {
            Cotacao cotacao = cotarMercado(m, lote);
            if (cotacao != null && cotacao.totalItens() < melhorTotal) {
                melhorTotal = cotacao.totalItens();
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
        // divide entre os compradores pelo maior resto (RN-07), em ordem crescente (RN-09)
        List<String> compradores = new ArrayList<>(listas.keySet());
        Collections.sort(compradores);

        Map<String, Map<String, BigDecimal>> valoresPorComprador = new LinkedHashMap<>();
        for (String c : compradores) {
            valoresPorComprador.put(c, new HashMap<>());
        }
        BigDecimal totalItensLote = BigDecimal.ZERO;
        for (String sku : lote.keySet()) {
            long linhaCentavos = paraCentavos(
                    Moeda.escala(melhorPrecos.get(sku).multiply(BigDecimal.valueOf(lote.get(sku)))));
            totalItensLote = totalItensLote.add(deCentavos(linhaCentavos));
            Map<String, Long> pesos = new LinkedHashMap<>();
            for (String c : compradores) {
                Integer q = listas.get(c).get(sku);
                pesos.put(c, q == null ? 0L : q.longValue());
            }
            Map<String, Long> partes = repartirMaiorResto(linhaCentavos, pesos);
            for (String c : compradores) {
                if (listas.get(c).containsKey(sku)) {
                    valoresPorComprador.get(c).put(sku, deCentavos(partes.get(c)));
                }
            }
        }

        Map<String, Long> pesosFrete = new LinkedHashMap<>();
        Map<String, BigDecimal> subtotais = new LinkedHashMap<>();
        for (String c : compradores) {
            BigDecimal sub = BigDecimal.ZERO;
            for (BigDecimal v : valoresPorComprador.get(c).values()) {
                sub = sub.add(v);
            }
            sub = Moeda.escala(sub);
            subtotais.put(c, sub);
            pesosFrete.put(c, paraCentavos(sub));
        }
        long freteCentavos = paraCentavos(Moeda.escala(freteLote));
        Map<String, Long> fretes = repartirMaiorResto(freteCentavos, pesosFrete);
        BigDecimal totalLote = Moeda.escala(totalItensLote.add(deCentavos(freteCentavos)));

        for (String c : compradores) {
            Map<String, Integer> l = listas.get(c);
            Pedido p = new Pedido();
            p.setId(protocolo + "-" + c);
            p.setCompradorId(c);
            p.setMercado(nomeVencedor);
            p.setProtocolo(protocolo);
            p.setItens(l);
            p.setValoresPorSku(valoresPorComprador.get(c));
            p.setSubtotal(subtotais.get(c));
            BigDecimal f = deCentavos(fretes.get(c));
            p.setFrete(f);
            p.setTotal(Moeda.escala(subtotais.get(c).add(f)));
            r.pedidos.add(p);
            repo.salvar(p);
        }
        r.totalLote = totalLote;
        listas.clear();
        return r;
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

    private static long paraCentavos(BigDecimal valor) {
        return valor.movePointRight(Moeda.ESCALA).longValueExact();
    }

    private static BigDecimal deCentavos(long centavos) {
        return BigDecimal.valueOf(centavos, Moeda.ESCALA);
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
            double totalItens = 0;
            for (String sku : lote.keySet()) {
                BigDecimal preco = precosRecebidos.get(sku);
                if (preco == null || preco.compareTo(PRECO_MINIMO) < 0) {
                    LOGGER.warning("Cotação desqualificada por item do lote sem preço válido.");
                    return null;
                }
                precos.put(sku, preco);
                totalItens += preco.doubleValue() * lote.get(sku);
            }
            BigDecimal frete = mercado.frete(lote);
            if (frete == null || frete.signum() < 0) {
                LOGGER.warning("Cotação desqualificada por frete inválido.");
                return null;
            }
            return new Cotacao(nome, Map.copyOf(precos), frete, totalItens);
        } catch (MercadoIndisponivelException | RuntimeException e) {
            LOGGER.warning("Cotação desqualificada por falha na consulta ao mercado.");
            return null;
        }
    }

    private record Cotacao(String nome, Map<String, BigDecimal> precos, BigDecimal frete, double totalItens) {}
}
