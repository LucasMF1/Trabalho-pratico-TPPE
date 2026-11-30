package supercompras;

import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * RN-01: o identificador de comprador deve casar inteiro com
 * [a-z0-9][a-z0-9_.-]{2,29}. Qualquer outra coisa lanca EntradaInvalidaException.
 */
public class ValidacaoCompradorTest {

    private static final Map<String, Integer> LISTA = Map.of("LEI-0001", 1);

    private SistemaCompras novoSistema() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00");
        return new SistemaCompras(List.of(m), new RepositorioMemoria());
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorNulo() {
        novoSistema().receberLista(null, LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorVazio() {
        novoSistema().receberLista("", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorCurtoDemais() {
        novoSistema().receberLista("ab", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorLongoDemais() {
        novoSistema().receberLista("a".repeat(31), LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComMaiuscula() {
        novoSistema().receberLista("Ana", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComAcento() {
        novoSistema().receberLista("joão", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComQuebraDeLinhaNoFinal() {
        novoSistema().receberLista("ana\n", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComQuebraDeLinhaNoInicio() {
        novoSistema().receberLista("\nana", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComQuebraDeLinhaNoMeio() {
        novoSistema().receberLista("ana\nbia", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComEspacoNoMeio() {
        novoSistema().receberLista("ana silva", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComEspacoNasPontas() {
        novoSistema().receberLista(" ana ", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorSoComEspacos() {
        novoSistema().receberLista("     ", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComTab() {
        novoSistema().receberLista("ana\tbia", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComecandoComSimbolo() {
        novoSistema().receberLista("_ana", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComecandoComPonto() {
        novoSistema().receberLista(".ana", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComecandoComHifen() {
        novoSistema().receberLista("-ana", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComCaractereForaDaLista() {
        novoSistema().receberLista("ana@mail", LISTA);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComLetraCirilicaParecidaComAscii() {
        novoSistema().receberLista("аna", LISTA); // 'а' cirilico, igual a 'a' na tela
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaCompradorComDigitoNaoAscii() {
        novoSistema().receberLista("ana١٢٣", LISTA); // digitos arabicos
    }

    @Test
    public void aceitaCompradorNosLimitesDoFormato() {
        SistemaCompras s = novoSistema();
        s.receberLista("abc", LISTA);
        s.receberLista("a".repeat(30), LISTA);
        s.receberLista("0a.b_c-d", LISTA);
    }
}
