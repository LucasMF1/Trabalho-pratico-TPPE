package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * RN-02: cada comprador pode enviar uma unica lista por rodada; a segunda e
 * invalida. Entrada invalida nao deixa nenhum rastro: o sistema fica exatamente
 * como estava, inclusive o identificador do comprador continua livre.
 */
public class ListaUnicaPorRodadaTest {

    private SistemaCompras novoSistema() {
        MercadoFake m = new MercadoFake("mercado")
                .preco("LEI-0001", "1.00")
                .preco("ARR-0002", "2.00");
        return new SistemaCompras(List.of(m), new RepositorioMemoria());
    }

    private static void enviarEsperandoRejeicao(SistemaCompras s, String id, Map<String, Integer> itens) {
        try {
            s.receberLista(id, itens);
            fail("deveria rejeitar a lista");
        } catch (EntradaInvalidaException esperado) {
            // ok
        }
    }

    private static Pedido pedidoDe(ResultadoRodada r, String compradorId) {
        for (Pedido p : r.getPedidos()) {
            if (p.getCompradorId().equals(compradorId)) {
                return p;
            }
        }
        throw new AssertionError("sem pedido para " + compradorId);
    }

    // ---------- uma lista por rodada ----------

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSegundaListaDoMesmoCompradorNaRodada() {
        SistemaCompras s = novoSistema();
        s.receberLista("ana", Map.of("LEI-0001", 1));
        s.receberLista("ana", Map.of("ARR-0002", 5));
    }

    @Test
    public void segundaListaRejeitadaNaoAlteraAPrimeira() {
        SistemaCompras s = novoSistema();
        s.receberLista("ana", Map.of("LEI-0001", 1));
        enviarEsperandoRejeicao(s, "ana", Map.of("ARR-0002", 5));

        ResultadoRodada r = s.fecharRodada();

        assertEquals(1, r.getPedidos().size());
        assertEquals(Map.of("LEI-0001", 1), pedidoDe(r, "ana").getItens());
    }

    @Test
    public void segundaListaIgualAPrimeiraTambemERejeitada() {
        SistemaCompras s = novoSistema();
        s.receberLista("ana", Map.of("LEI-0001", 1));
        enviarEsperandoRejeicao(s, "ana", Map.of("LEI-0001", 1));

        assertEquals(Map.of("LEI-0001", 1), pedidoDe(s.fecharRodada(), "ana").getItens());
    }

    @Test
    public void compradoresDiferentesEnviamUmaListaCada() {
        SistemaCompras s = novoSistema();
        s.receberLista("ana", Map.of("LEI-0001", 1));
        s.receberLista("bia", Map.of("ARR-0002", 2));

        ResultadoRodada r = s.fecharRodada();

        assertEquals(2, r.getPedidos().size());
        assertEquals(Map.of("LEI-0001", 1), pedidoDe(r, "ana").getItens());
        assertEquals(Map.of("ARR-0002", 2), pedidoDe(r, "bia").getItens());
    }

    @Test
    public void depoisDeUmaRodadaConcluidaOCompradorPodeEnviarNovaLista() {
        SistemaCompras s = novoSistema();
        s.receberLista("ana", Map.of("LEI-0001", 1));
        s.fecharRodada();

        s.receberLista("ana", Map.of("ARR-0002", 3));

        assertEquals(Map.of("ARR-0002", 3), pedidoDe(s.fecharRodada(), "ana").getItens());
    }

    // ---------- sem rastro ----------

    @Test
    public void listaInvalidaNaoOcupaOIdentificadorDoComprador() {
        SistemaCompras s = novoSistema();
        enviarEsperandoRejeicao(s, "ana", Map.of("LEI-0001", 0));

        s.receberLista("ana", Map.of("LEI-0001", 2)); // o id continua livre

        assertEquals(Map.of("LEI-0001", 2), pedidoDe(s.fecharRodada(), "ana").getItens());
    }

    @Test
    public void listaComSkuInvalidoNaoOcupaOIdentificadorDoComprador() {
        SistemaCompras s = novoSistema();
        enviarEsperandoRejeicao(s, "ana", Map.of("lei-0001", 1));

        s.receberLista("ana", Map.of("LEI-0001", 1));

        assertEquals(Map.of("LEI-0001", 1), pedidoDe(s.fecharRodada(), "ana").getItens());
    }

    @Test
    public void rejeicaoNaoAlteraAsListasDeOutrosCompradores() {
        SistemaCompras s = novoSistema();
        s.receberLista("bia", Map.of("ARR-0002", 2));
        enviarEsperandoRejeicao(s, "ana", Map.of("LEI-0001", 1000));
        enviarEsperandoRejeicao(s, "bia", Map.of("LEI-0001", 1)); // duplicada

        ResultadoRodada r = s.fecharRodada();

        assertEquals(1, r.getPedidos().size());
        assertEquals(Map.of("ARR-0002", 2), pedidoDe(r, "bia").getItens());
    }
}
