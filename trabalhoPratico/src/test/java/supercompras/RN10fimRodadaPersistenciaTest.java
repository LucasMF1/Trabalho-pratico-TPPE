package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * RN-10: encerramento da rodada e falhas de persistência.
 *
 * Cobre: fecharRodada() sem listas pendentes lança IllegalStateException
 * (inclusive logo depois de uma rodada bem-sucedida, pois as listas foram
 * consumidas); a falha de um pedido não impede o salvamento dos demais; ao
 * final lança-se uma única PersistenciaException cuja mensagem contém o
 * protocolo e o mercado da compra confirmada, com a primeira falha como causa
 * e as demais falhas suprimidas.
 */
public class RN10fimRodadaPersistenciaTest {

    private MercadoFake mercado() {
        return new MercadoFake("super-norte").preco("LEI-0001", "1.00").frete("1.00");
    }

    private Map<String, Integer> lista() {
        return Map.of("LEI-0001", 2);
    }

    @Test(expected = IllegalStateException.class)
    public void rodadaSemListasLancaEstadoIlegal() {
        SistemaCompras s = new SistemaCompras(List.of(mercado()), new RepositorioMemoria());
        s.fecharRodada();
    }

    @Test(expected = IllegalStateException.class)
    public void fecharDuasVezesSeguidasLancaEstadoIlegal() {
        SistemaCompras s = new SistemaCompras(List.of(mercado()), new RepositorioMemoria());
        s.receberLista("ana", lista());
        s.fecharRodada();
        s.fecharRodada();
    }

    @Test
    public void falhaDeUmPedidoNaoImpedeOsDemais() {
        SistemaCompras s = new SistemaCompras(List.of(mercado()), new RepositorioMemoriaFalhaUnica());
        s.receberLista("ana", lista());
        s.receberLista("bia", lista());

        try {
            s.fecharRodada();
            fail("esperava PersistenciaException por causa da falha no primeiro salvamento");
        } catch (PersistenciaException esperada) {
            // ana (primeira em ordem) falha; bia deve ter sido salva mesmo assim
        }

        assertEquals(0, s.repo.buscarPorComprador("ana").size());
        assertEquals(1, s.repo.buscarPorComprador("bia").size());
    }

    @Test
    public void mensagemDaExcecaoContemProtocoloEMercado() {
        SistemaCompras s = new SistemaCompras(List.of(mercado()), new RepositorioMemoriaFalhaUnica());
        s.receberLista("ana", lista());
        s.receberLista("bia", lista());

        try {
            s.fecharRodada();
            fail("esperava PersistenciaException");
        } catch (PersistenciaException esperada) {
            assertTrue("mensagem deve conter o protocolo da compra",
                    esperada.getMessage().contains("PROTO"));
            assertTrue("mensagem deve conter o nome do mercado",
                    esperada.getMessage().contains("super-norte"));
        }
    }

    @Test
    public void causaDaExcecaoEaPrimeiraFalhaOriginal() {
        SistemaCompras s = new SistemaCompras(List.of(mercado()), new RepositorioMemoriaFalhaUnica());
        s.receberLista("ana", lista());
        s.receberLista("bia", lista());

        try {
            s.fecharRodada();
            fail("esperava PersistenciaException");
        } catch (PersistenciaException esperada) {
            assertNotNull("a causa deve ser preservada", esperada.getCause());
            assertEquals("falha simulada de persistencia", esperada.getCause().getMessage());
        }
    }

    @Test
    public void variasFalhasGeramUmaUnicaExcecaoComAsDemaisSuprimidas() {
        SistemaCompras s = new SistemaCompras(List.of(mercado()), new RepositorioMemoriaFalho(2));
        s.receberLista("ana", lista());
        s.receberLista("bia", lista());
        s.receberLista("caio", lista());
        s.receberLista("dani", lista());

        try {
            s.fecharRodada();
            fail("esperava PersistenciaException");
        } catch (PersistenciaException esperada) {
            // falha no 2o e no 4o salvamento (bia e dani): uma lançada, outra suprimida
            assertEquals(1, esperada.getSuppressed().length);
        }

        assertEquals(1, s.repo.buscarPorComprador("ana").size());
        assertEquals(0, s.repo.buscarPorComprador("bia").size());
        assertEquals(1, s.repo.buscarPorComprador("caio").size());
        assertEquals(0, s.repo.buscarPorComprador("dani").size());
    }
}
