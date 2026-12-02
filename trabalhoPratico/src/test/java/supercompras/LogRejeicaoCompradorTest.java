package supercompras;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * RN-01 + RN-02: a rejeicao de um identificador invalido e registrada com
 * java.util.logging (WARNING ou superior), em uma unica linha, sem repetir a
 * entrada bruta. A mensagem da excecao tambem nao pode conter o valor rejeitado.
 * Como a suite oculta, o teste anexa um handler ao logger raiz.
 */
public class LogRejeicaoCompradorTest {

    private static final String ATAQUE = "ATAQUE\nlinha forjada";

    private final List<LogRecord> registros = new ArrayList<>();
    private final Handler capturador = new Handler() {
        @Override public void publish(LogRecord registro) { registros.add(registro); }
        @Override public void flush() { }
        @Override public void close() { }
    };
    private final Logger raiz = Logger.getLogger("");

    @Before
    public void anexarCapturador() {
        raiz.addHandler(capturador);
    }

    @After
    public void removerCapturador() {
        raiz.removeHandler(capturador);
    }

    private SistemaCompras novoSistema() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00");
        return new SistemaCompras(List.of(m), new RepositorioMemoria());
    }

    private void enviarIdRejeitado(String id) {
        try {
            novoSistema().receberLista(id, Map.of("LEI-0001", 1));
            fail("deveria rejeitar o identificador");
        } catch (EntradaInvalidaException esperado) {
            // ok
        }
    }

    private List<String> mensagensWarning() {
        SimpleFormatter formatador = new SimpleFormatter();
        List<String> mensagens = new ArrayList<>();
        for (LogRecord r : registros) {
            if (r.getLevel().intValue() >= Level.WARNING.intValue()) {
                mensagens.add(formatador.formatMessage(r));
            }
        }
        return mensagens;
    }

    @Test
    public void registraRejeicaoEmLogWarning() {
        enviarIdRejeitado("AB");

        assertFalse("rejeicao deve gerar log WARNING", mensagensWarning().isEmpty());
    }

    @Test
    public void logDaRejeicaoNaoRepeteAEntradaBruta() {
        enviarIdRejeitado(ATAQUE);

        List<String> mensagens = mensagensWarning();
        assertFalse("rejeicao deve gerar log WARNING", mensagens.isEmpty());
        for (String msg : mensagens) {
            assertFalse("log nao pode repetir a entrada", msg.contains("ATAQUE"));
            assertFalse("log nao pode repetir a entrada", msg.contains("linha forjada"));
        }
    }

    @Test
    public void logDaRejeicaoTemUmaUnicaLinha() {
        enviarIdRejeitado(ATAQUE);

        List<String> mensagens = mensagensWarning();
        assertFalse("rejeicao deve gerar log WARNING", mensagens.isEmpty());
        for (String msg : mensagens) {
            assertFalse("log com quebra de linha", msg.contains("\n") || msg.contains("\r"));
        }
    }

    @Test
    public void mensagemDaExcecaoNaoContemOValorRejeitado() {
        try {
            novoSistema().receberLista(ATAQUE, Map.of("LEI-0001", 1));
            fail("deveria rejeitar o identificador");
        } catch (EntradaInvalidaException e) {
            assertTrue(e.getMessage() != null && !e.getMessage().isBlank());
            assertFalse(e.getMessage().contains("ATAQUE"));
            assertFalse(e.getMessage().contains("linha forjada"));
        }
    }
}
