package supercompras;

import static org.junit.Assert.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class CotacaoTest {

    @Test
    public void desqualificaMercadoComNomeNulo() {
        assertMercadoDesqualificado(mercadoComPreco(null, "0.01"));
    }

    @Test
    public void desqualificaMercadoComNomeEmBranco() {
        assertMercadoDesqualificado(mercadoComPreco(" ", "0.01"));
    }

    @Test
    public void desqualificaMapaDePrecosNulo() {
        MercadoFake mercado = new MercadoFake("sem precos");
        mercado.precos = null;

        assertMercadoDesqualificado(mercado);
    }

    @Test
    public void desqualificaPrecoNuloParaSkuDoLote() {
        MercadoFake mercado = new MercadoFake("preco nulo");
        mercado.precos.put("LEI-0001", null);

        assertMercadoDesqualificado(mercado);
    }

    @Test
    public void desqualificaPrecoAbaixoDeUmCentavo() {
        assertMercadoDesqualificado(mercadoComPreco("preco baixo", "0.009"));
    }

    @Test
    public void aceitaPrecoDeExatamenteUmCentavo() {
        MercadoFake mercado = mercadoComPreco("preco minimo", "0.01");

        fecharRodada(mercado);

        assertEquals(1, mercado.tentativasCompra);
    }

    @Test
    public void preservaPrecisaoDoPrecoEIgnoraSkuExtra() {
        MercadoFake mercado = mercadoComPreco("preco preciso", "0.0101");
        mercado.precos.put("ARR-0002", null);

        fecharRodada(mercado);

        assertEquals(Map.of("LEI-0001", new BigDecimal("0.0101")), mercado.precosRecebidosNaCompra);
    }

    @Test
    public void preservaPrecoCotadoQuandoMercadoAlteraMapaDuranteFrete() {
        MercadoFake mercado = new MercadoFake("mercado") {
            @Override
            public BigDecimal frete(Map<String, Integer> itens) {
                preco("LEI-0001", "99.00");
                return super.frete(itens);
            }
        }.preco("LEI-0001", "2.00");

        fecharRodada(mercado);

        assertEquals(new BigDecimal("99.00"), mercado.precos.get("LEI-0001"));
        assertEquals(Map.of("LEI-0001", new BigDecimal("2.00")), mercado.precosRecebidosNaCompra);
    }

    @Test
    public void desqualificaFreteNulo() {
        MercadoFake mercado = mercadoComPreco("frete nulo", "0.01");
        mercado.frete = null;

        assertMercadoDesqualificado(mercado);
    }

    @Test
    public void desqualificaFreteNegativo() {
        assertMercadoDesqualificado(mercadoComPreco("frete negativo", "0.01").frete("-0.001"));
    }

    @Test
    public void consultaPrecosAntesDoFreteEmCadaMercadoEAceitaFreteZero() {
        MercadoFake maisCaro = mercadoComPreco("mais caro", "2.00").frete("1.00");
        MercadoFake freteZero = mercadoComPreco("frete zero", "1.00").frete("0.00");

        ResultadoRodada resultado = fecharRodada(maisCaro, freteZero);

        assertEquals(List.of("precos", "frete"), maisCaro.chamadas);
        assertEquals(List.of("precos", "frete", "compra"), freteZero.chamadas);
        assertEquals(0, resultado.getPedidos().get(0).getFrete().signum());
    }

    private MercadoFake mercadoComPreco(String nome, String preco) {
        return new MercadoFake(nome).preco("LEI-0001", preco);
    }

    private ResultadoRodada fecharRodada(MercadoFake... mercados) {
        SistemaCompras sistema = new SistemaCompras(List.of(mercados), new RepositorioMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        return sistema.fecharRodada();
    }

    private void assertMercadoDesqualificado(MercadoFake invalido) {
        MercadoFake valido = mercadoComPreco("valido", "1.00");

        ResultadoRodada resultado = fecharRodada(invalido, valido);

        assertEquals(0, invalido.tentativasCompra);
        assertEquals(1, valido.tentativasCompra);
        assertEquals("valido", resultado.getMercadoVencedor());
    }

    @Test
    public void mercadoComSkuAusenteNaoRecebeTentativaDeCompra() {
        MercadoFake incompleto = new MercadoFake("incompleto").preco("LEI-0001", "1.00");
        MercadoFake completo = new MercadoFake("completo")
                .preco("LEI-0001", "1.00")
                .preco("ARR-0002", "2.00");
        SistemaCompras sistema = new SistemaCompras(List.of(incompleto, completo), new RepositorioMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        sistema.receberLista("bia", Map.of("LEI-0001", 3, "ARR-0002", 1));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals(0, incompleto.tentativasCompra);
        assertEquals(1, completo.tentativasCompra);
        assertEquals("completo", resultado.getMercadoVencedor());
    }
}
