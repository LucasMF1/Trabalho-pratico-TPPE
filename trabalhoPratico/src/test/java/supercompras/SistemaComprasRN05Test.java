package supercompras;

import static org.junit.Assert.assertEquals;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** Testes de caracterização da regra RN-05: total de um mercado. */
public class SistemaComprasRN05Test {

    @Test
    public void deveConsiderarFreteAoEscolherMercado() {
        MercadoFalso mercadoA = mercado(
            "Mercado A",
            precos("ARROZ", "10.00"),
            "5.00"
        );

        MercadoFalso mercadoB = mercado(
            "Mercado B",
            precos("ARROZ", "12.00"),
            "0.00"
        );

        ResultadoRodada resultado = fecharRodada(
            Map.of("ARROZ", 1),
            mercadoA,
            mercadoB
        );

        assertEquals("Mercado B",
            resultado.getMercadoVencedor());
    }


    @Test
    public void deveArredondarCadaLinhaAntesDeSomar() {
        MercadoFalso mercadoA = mercado(
            "Mercado A",
            precos(
                "ITEM-1", "0.00495",
                "ITEM-2", "0.00495"
            ),
            "0.00"
        );

        MercadoFalso mercadoB = mercado(
            "Mercado B",
            precos(
                "ITEM-1", "0.0098",
                "ITEM-2", "0.0000"
            ),
            "0.00"
        );

        ResultadoRodada resultado = fecharRodada(
            Map.of("ITEM-1", 1, "ITEM-2", 1),
            mercadoA,
            mercadoB
        );

        assertEquals("Mercado A",
            resultado.getMercadoVencedor());
    }


    @Test
    public void deveAplicarHalfEvenEManterDuasCasasDecimaisNoTotal() {
        MercadoFalso mercado = mercado(
            "Mercado A",
            precos("ITEM-1", "1.005"),
            "0.00"
        );

        ResultadoRodada resultado = fecharRodada(
            Map.of("ITEM-1", 1),
            mercado
        );

        assertEquals(
            new BigDecimal("1.00"),
            resultado.getTotalLote()
        );
    }

    // Métodos auxiliares para os testes

    private ResultadoRodada fecharRodada(
            Map<String, Integer> itens,
            Mercado... mercados) {

        SistemaCompras sistema = new SistemaCompras(
            List.of(mercados),
            new PedidoRepositorioMemoria()
        );

        sistema.receberLista("comprador-teste", itens);

        return sistema.fecharRodada();
    }

    private MercadoFalso mercado(
            String nome,
            Map<String, BigDecimal> precos,
            String frete) {

        return new MercadoFalso(
            nome,
            precos,
            new BigDecimal(frete)
        );
    }

    private Map<String, BigDecimal> precos(String... skuEValor) {
        Map<String, BigDecimal> precos = new LinkedHashMap<>();

        for (int i = 0; i < skuEValor.length; i += 2) {
            precos.put(
                skuEValor[i],
                new BigDecimal(skuEValor[i + 1])
            );
        }

        return precos;
    }
}
