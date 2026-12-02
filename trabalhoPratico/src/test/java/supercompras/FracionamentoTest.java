package supercompras;

import static org.junit.Assert.assertEquals;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * RN-07: fracionamento pelo método do maior resto (linha do lote e frete).
 * A soma dos totais dos pedidos é exatamente o totalLote; a soma dos valores
 * de cada SKU é exatamente a linha arredondada do lote.
 */
public class FracionamentoTest {

    private Pedido doComprador(List<Pedido> pedidos, String id) {
        for (Pedido p : pedidos) {
            if (p.getCompradorId().equals(id)) {
                return p;
            }
        }
        throw new AssertionError("pedido de " + id + " não encontrado");
    }

    /** Apêndice do enunciado: 1000 centavos, pesos 1/2/4 → 1,43 / 2,86 / 5,71. */
    @Test
    public void reparteLinhaDoLotePeloMaiorRestoComoNoApendice() {
        BigDecimal preco = new BigDecimal("10.00").divide(new BigDecimal("7"), 20, RoundingMode.HALF_EVEN);
        MercadoFake m = new MercadoFake("mercado");
        m.precos.put("LEI-0001", preco);
        m.frete("0.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));
        s.receberLista("bia", Map.of("LEI-0001", 2));
        s.receberLista("caio", Map.of("LEI-0001", 4));

        List<Pedido> pedidos = s.fecharRodada().getPedidos();

        assertEquals(new BigDecimal("1.43"), doComprador(pedidos, "ana").getValoresPorSku().get("LEI-0001"));
        assertEquals(new BigDecimal("2.86"), doComprador(pedidos, "bia").getValoresPorSku().get("LEI-0001"));
        assertEquals(new BigDecimal("5.71"), doComprador(pedidos, "caio").getValoresPorSku().get("LEI-0001"));
    }

    /**
     * round(preço×qty local) pode diferir do maior resto sobre a linha do lote:
     * 1,004 × 2 = 2,008 → linha 2,01; partes locais dariam 1,00+1,00.
     */
    @Test
    public void somaDosValoresDoSkuIgualALinhaArredondadaDoLote() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.004").frete("0.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));
        s.receberLista("bia", Map.of("LEI-0001", 1));

        ResultadoRodada r = s.fecharRodada();
        BigDecimal somaValores = BigDecimal.ZERO;
        for (Pedido p : r.getPedidos()) {
            somaValores = somaValores.add(p.getValoresPorSku().get("LEI-0001"));
        }

        assertEquals(new BigDecimal("2.01"), Moeda.escala(somaValores));
        assertEquals(new BigDecimal("1.01"), doComprador(r.getPedidos(), "ana").getValoresPorSku().get("LEI-0001"));
        assertEquals(new BigDecimal("1.00"), doComprador(r.getPedidos(), "bia").getValoresPorSku().get("LEI-0001"));
    }

    @Test
    public void reparteFreteProporcionalAoSubtotalPeloMaiorResto() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00").frete("3.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));
        s.receberLista("bia", Map.of("LEI-0001", 3));

        List<Pedido> pedidos = s.fecharRodada().getPedidos();

        // Subtotais 1,00 e 3,00 (pesos 100 e 300); frete 300 centavos → 0,75 e 2,25.
        assertEquals(new BigDecimal("0.75"), doComprador(pedidos, "ana").getFrete());
        assertEquals(new BigDecimal("2.25"), doComprador(pedidos, "bia").getFrete());
    }

    @Test
    public void somaDosTotaisDosPedidosIgualAoTotalLote() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00").frete("3.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));
        s.receberLista("bia", Map.of("LEI-0001", 3));

        ResultadoRodada r = s.fecharRodada();
        BigDecimal somaTotais = BigDecimal.ZERO;
        for (Pedido p : r.getPedidos()) {
            somaTotais = somaTotais.add(p.getTotal());
        }

        // totalLote = linha do lote (4,00) + frete (3,00).
        assertEquals(new BigDecimal("7.00"), r.getTotalLote());
        assertEquals(r.getTotalLote(), Moeda.escala(somaTotais));
    }

    @Test
    public void empateDeRestoPriorizaMenorIdentificadorDeComprador() {
        // Linha 0,05 (5 centavos), pesos iguais: sobra 1 centavo → vai para "ana".
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "0.025").frete("0.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        Map<String, Integer> um = new HashMap<>();
        um.put("LEI-0001", 1);
        s.receberLista("bia", um);
        s.receberLista("ana", Map.of("LEI-0001", 1));

        List<Pedido> pedidos = s.fecharRodada().getPedidos();

        assertEquals(new BigDecimal("0.03"), doComprador(pedidos, "ana").getValoresPorSku().get("LEI-0001"));
        assertEquals(new BigDecimal("0.02"), doComprador(pedidos, "bia").getValoresPorSku().get("LEI-0001"));
    }
}
