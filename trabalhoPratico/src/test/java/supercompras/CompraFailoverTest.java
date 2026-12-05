package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * RN-08: compra com fail-over — percorre cotações válidas da menor para a maior,
 * para na primeira compra ok, propaga Error, e mantém listas pendentes se falhar.
 */
public class CompraFailoverTest {

    @Test
    public void fazFailoverParaProximoQuandoCompraDoMaisBaratoFalha() {
        MercadoFake barato = new MercadoFake("barato").preco("LEI-0001", "1.00");
        barato.erroCompra = new MercadoIndisponivelException("fora do ar");
        MercadoFake caro = new MercadoFake("caro").preco("LEI-0001", "2.00");
        caro.protocolo = "OK-CARO";
        SistemaCompras s = new SistemaCompras(List.of(barato, caro), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada r = s.fecharRodada();

        assertEquals(1, barato.tentativasCompra);
        assertEquals(1, caro.tentativasCompra);
        assertEquals("caro", r.getMercadoVencedor());
        assertEquals("OK-CARO", r.getProtocolo());
    }

    @Test
    public void protocoloNuloOuEmBrancoContaComoFalhaESegueFailOver() {
        MercadoFake barato = new MercadoFake("barato").preco("LEI-0001", "1.00");
        barato.protocolo = "   ";
        MercadoFake caro = new MercadoFake("caro").preco("LEI-0001", "2.00");
        caro.protocolo = "PROTO-2";
        SistemaCompras s = new SistemaCompras(List.of(barato, caro), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada r = s.fecharRodada();

        assertEquals(1, barato.tentativasCompra);
        assertEquals(1, caro.tentativasCompra);
        assertEquals("caro", r.getMercadoVencedor());
        assertEquals("PROTO-2", r.getProtocolo());
    }

    @Test
    public void naPrimeiraCompraOkParaENuncaCompraEmDoisMercados() {
        MercadoFake barato = new MercadoFake("barato").preco("LEI-0001", "1.00");
        MercadoFake caro = new MercadoFake("caro").preco("LEI-0001", "2.00");
        SistemaCompras s = new SistemaCompras(List.of(barato, caro), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        s.fecharRodada();

        assertEquals(1, barato.tentativasCompra);
        assertEquals(0, caro.tentativasCompra);
    }

    @Test
    public void tentaCotacoesDaMenorParaAMaiorTotal() {
        List<String> ordemCompra = new ArrayList<>();
        MercadoFake caro = mercadoQueRegistraCompra("caro", "3.00", ordemCompra, false);
        MercadoFake medio = mercadoQueRegistraCompra("medio", "2.00", ordemCompra, false);
        MercadoFake barato = mercadoQueRegistraCompra("barato", "1.00", ordemCompra, true);

        // Ordem de entrada diferente da ordem por total
        SistemaCompras s = new SistemaCompras(List.of(caro, medio, barato), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        s.fecharRodada();

        assertEquals(List.of("barato"), ordemCompra);
    }

    @Test
    public void aposFalhasSegueAOrdemCrescenteDeTotal() {
        List<String> ordemCompra = new ArrayList<>();
        MercadoFake caro = mercadoQueRegistraCompra("caro", "3.00", ordemCompra, true);
        MercadoFake medio = mercadoQueRegistraCompra("medio", "2.00", ordemCompra, false);
        MercadoFake barato = mercadoQueRegistraCompra("barato", "1.00", ordemCompra, false);

        SistemaCompras s = new SistemaCompras(List.of(caro, medio, barato), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        s.fecharRodada();

        assertEquals(List.of("barato", "medio", "caro"), ordemCompra);
    }

    private static MercadoFake mercadoQueRegistraCompra(
            String nome, String preco, List<String> ordemCompra, boolean sucesso) {
        return new MercadoFake(nome) {
            @Override
            public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precos)
                    throws MercadoIndisponivelException {
                ordemCompra.add(nome());
                tentativasCompra++;
                chamadas.add("compra");
                if (!sucesso) {
                    throw new MercadoIndisponivelException("falhou");
                }
                return "OK-" + nome();
            }
        }.preco("LEI-0001", preco);
    }

    @Test
    public void semNenhumaCotacaoValidaLancaSemCotacaoValidaException() {
        MercadoFake invalido = new MercadoFake(" ");
        invalido.preco("LEI-0001", "1.00");
        SistemaCompras s = new SistemaCompras(List.of(invalido), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        assertThrows(SemCotacaoValidaException.class, s::fecharRodada);
        assertFalse(s.listas.isEmpty());
    }

    @Test
    public void todasComprasFalhamLancaCompraNaoRealizadaEMantemListasPendentes() {
        MercadoFake a = new MercadoFake("a").preco("LEI-0001", "1.00");
        a.erroCompra = new MercadoIndisponivelException("fora");
        MercadoFake b = new MercadoFake("b").preco("LEI-0001", "2.00");
        b.protocolo = null;
        SistemaCompras s = new SistemaCompras(List.of(a, b), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        assertThrows(CompraNaoRealizadaException.class, s::fecharRodada);
        assertEquals(1, s.listas.size());
        assertTrue(s.listas.containsKey("ana"));
    }

    @Test
    public void runtimeExceptionNaCompraTambemDisparaFailOver() {
        MercadoFake barato = new MercadoFake("barato") {
            @Override
            public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precos) {
                tentativasCompra++;
                chamadas.add("compra");
                throw new IllegalStateException("boom");
            }
        }.preco("LEI-0001", "1.00");
        MercadoFake caro = new MercadoFake("caro").preco("LEI-0001", "2.00");
        caro.protocolo = "SALVO";
        SistemaCompras s = new SistemaCompras(List.of(barato, caro), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada r = s.fecharRodada();

        assertEquals("caro", r.getMercadoVencedor());
        assertEquals("SALVO", r.getProtocolo());
    }

    @Test
    public void propagaErrorDaCompraSemCapturar() {
        MercadoFake mercado = new MercadoFake("mercado") {
            @Override
            public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precos) {
                throw new OutOfMemoryError("jvm");
            }
        }.preco("LEI-0001", "1.00");
        SistemaCompras s = new SistemaCompras(List.of(mercado), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        assertThrows(OutOfMemoryError.class, s::fecharRodada);
    }

    @Test
    public void entregaLoteEPrecosImutaveisSomenteComSkusDoLote() {
        MercadoFake mercado = new MercadoFake("mercado") {
            @Override
            public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios)
                    throws MercadoIndisponivelException {
                assertThrows(UnsupportedOperationException.class, () -> itens.put("HACK", 1));
                assertThrows(UnsupportedOperationException.class,
                        () -> precosUnitarios.put("HACK", BigDecimal.ONE));
                assertEquals(Map.of("LEI-0001", 2), itens);
                assertEquals(Map.of("LEI-0001", new BigDecimal("1.50")), precosUnitarios);
                return super.comprar(itens, precosUnitarios);
            }
        }.preco("LEI-0001", "1.50");
        mercado.precos.put("EXTRA-9999", new BigDecimal("9.99"));
        SistemaCompras s = new SistemaCompras(List.of(mercado), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 2));

        s.fecharRodada();

        assertEquals(1, mercado.tentativasCompra);
    }
}
