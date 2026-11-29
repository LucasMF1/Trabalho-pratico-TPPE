package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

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

    @Test
    public void consultaProximoMercadoQuandoCotacaoFicaIndisponivel() {
        MercadoFake mercado = new MercadoFake("indisponivel") {
            @Override
            public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens)
                    throws MercadoIndisponivelException {
                throw new MercadoIndisponivelException("fora do ar");
            }
        };

        assertMercadoDesqualificado(mercado);
    }

    @Test
    public void consultaProximoMercadoAposFalhaNoFreteERegistraAvisoSeguro() {
        MercadoFake mercado = new MercadoFake("nome externo\nlinha forjada") {
            @Override
            public BigDecimal frete(Map<String, Integer> itens) {
                throw new IllegalStateException("mensagem externa\nlinha forjada");
            }
        }.preco("LEI-0001", "0.01");
        List<LogRecord> registros = new ArrayList<>();
        Handler coletor = new Handler() {
            @Override
            public void publish(LogRecord registro) {
                registros.add(registro);
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        Logger logger = Logger.getLogger(SistemaCompras.class.getName());
        logger.addHandler(coletor);
        try {
            assertMercadoDesqualificado(mercado);
        } finally {
            logger.removeHandler(coletor);
        }

        assertEquals(1, registros.size());
        LogRecord registro = registros.get(0);
        assertEquals(Level.WARNING, registro.getLevel());
        assertEquals("Cotação desqualificada por falha na consulta ao mercado.", registro.getMessage());
        assertNull(registro.getThrown());
        assertNull(registro.getParameters());
    }

    @Test
    public void propagaErrorDaCotacaoSemConsultarOutroMercado() {
        Error falha = new AssertionError("falha grave");
        MercadoFake mercado = new MercadoFake("com falha") {
            @Override
            public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
                throw falha;
            }
        };
        MercadoFake proximo = mercadoComPreco("proximo", "1.00");

        assertSame(falha, assertThrows(Error.class, () -> fecharRodada(mercado, proximo)));
        assertEquals(0, mercado.tentativasCompra);
        assertEquals(List.of(), proximo.chamadas);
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
