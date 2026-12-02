package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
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
 * RN-02 + RN-11: toda rejeicao de lista e registrada com java.util.logging
 * (WARNING ou superior), em uma unica linha, sem repetir a entrada bruta; a
 * mensagem da excecao nao contem o valor rejeitado; System.out nao e logging e
 * a entrada do usuario nao e escrita nele. Como a suite oculta, o teste anexa
 * um handler ao logger raiz.
 */
public class LogRejeicaoListaTest {

    private static final String SKU_ATAQUE = "XYZ-0001\nFORJADO";
    private static final String ID_SECRETO = "zeca.secreto";

    private final List<LogRecord> registros = new ArrayList<>();
    private final Handler capturador = new Handler() {
        @Override public void publish(LogRecord registro) { registros.add(registro); }
        @Override public void flush() { }
        @Override public void close() { }
    };
    private final Logger raiz = Logger.getLogger("");
    private final ByteArrayOutputStream saidaPadrao = new ByteArrayOutputStream();
    private PrintStream saidaOriginal;

    @Before
    public void prepararCaptura() {
        raiz.addHandler(capturador);
        saidaOriginal = System.out;
        System.setOut(new PrintStream(saidaPadrao, true, StandardCharsets.UTF_8));
    }

    @After
    public void desfazerCaptura() {
        raiz.removeHandler(capturador);
        System.setOut(saidaOriginal);
    }

    private SistemaCompras novoSistema() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00");
        return new SistemaCompras(List.of(m), new RepositorioMemoria());
    }

    private static Map<String, Integer> listaCom(String sku, Integer quantidade) {
        Map<String, Integer> lista = new HashMap<>();
        lista.put(sku, quantidade);
        return lista;
    }

    private EntradaInvalidaException rejeitar(SistemaCompras s, String id, Map<String, Integer> itens) {
        try {
            s.receberLista(id, itens);
        } catch (EntradaInvalidaException e) {
            return e;
        }
        fail("deveria rejeitar a lista");
        return null;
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

    private List<String> todasAsMensagens() {
        SimpleFormatter formatador = new SimpleFormatter();
        List<String> mensagens = new ArrayList<>();
        for (LogRecord r : registros) {
            mensagens.add(formatador.formatMessage(r));
        }
        return mensagens;
    }

    /** Uma rejeicao gera exatamente um WARNING, em uma linha, sem os valores proibidos. */
    private void verificarLogSeguro(String... proibidos) {
        List<String> warnings = mensagensWarning();
        assertEquals("rejeicao deve gerar um log WARNING", 1, warnings.size());
        String msg = warnings.get(0);
        assertFalse("log com quebra de linha", msg.contains("\n") || msg.contains("\r"));
        for (String p : proibidos) {
            assertFalse("log repete a entrada: " + p, msg.contains(p));
        }
    }

    private static void verificarMensagemSemValor(EntradaInvalidaException e, String... proibidos) {
        assertFalse(e.getMessage() == null || e.getMessage().isBlank());
        for (String p : proibidos) {
            assertFalse("mensagem repete a entrada: " + p, e.getMessage().contains(p));
        }
    }

    // ---------- cada tipo de rejeicao gera log WARNING seguro ----------

    @Test
    public void listaNulaGeraLogWarning() {
        rejeitar(novoSistema(), ID_SECRETO, null);
        verificarLogSeguro(ID_SECRETO);
    }

    @Test
    public void listaVaziaGeraLogWarning() {
        rejeitar(novoSistema(), ID_SECRETO, new HashMap<>());
        verificarLogSeguro(ID_SECRETO);
    }

    @Test
    public void skuInvalidoGeraLogSemOSku() {
        rejeitar(novoSistema(), ID_SECRETO, listaCom(SKU_ATAQUE, 1));
        verificarLogSeguro(ID_SECRETO, "XYZ", "FORJADO");
    }

    @Test
    public void quantidadeInvalidaGeraLogSemAQuantidade() {
        rejeitar(novoSistema(), ID_SECRETO, listaCom("LEI-0001", 7777));
        verificarLogSeguro(ID_SECRETO, "LEI-0001", "7777");
    }

    @Test
    public void segundaListaGeraLogSemOComprador() {
        SistemaCompras s = novoSistema();
        s.receberLista(ID_SECRETO, listaCom("LEI-0001", 1));
        registros.clear();

        rejeitar(s, ID_SECRETO, listaCom("LEI-0001", 2));

        verificarLogSeguro(ID_SECRETO);
    }

    // ---------- mensagens das excecoes ----------

    @Test
    public void mensagemDeSkuInvalidoNaoContemOSku() {
        EntradaInvalidaException e = rejeitar(novoSistema(), ID_SECRETO, listaCom(SKU_ATAQUE, 1));
        verificarMensagemSemValor(e, ID_SECRETO, "XYZ", "FORJADO");
    }

    @Test
    public void mensagemDeQuantidadeInvalidaNaoContemOValor() {
        EntradaInvalidaException e = rejeitar(novoSistema(), ID_SECRETO, listaCom("LEI-0001", 7777));
        verificarMensagemSemValor(e, ID_SECRETO, "LEI-0001", "7777");
    }

    @Test
    public void mensagemDeSegundaListaNaoContemOComprador() {
        SistemaCompras s = novoSistema();
        s.receberLista(ID_SECRETO, listaCom("LEI-0001", 1));
        EntradaInvalidaException e = rejeitar(s, ID_SECRETO, listaCom("LEI-0001", 2));
        verificarMensagemSemValor(e, ID_SECRETO);
    }

    // ---------- lista aceita: nada de entrada bruta em log ou System.out ----------

    @Test
    public void listaAceitaNaoEscreveNoSystemOut() {
        novoSistema().receberLista(ID_SECRETO, listaCom("LEI-0001", 3));

        assertEquals("", saidaPadrao.toString(StandardCharsets.UTF_8));
    }

    @Test
    public void listaAceitaNaoRegistraAEntradaBrutaNoLog() {
        novoSistema().receberLista(ID_SECRETO, listaCom("LEI-0001", 3));

        for (String msg : todasAsMensagens()) {
            assertFalse(msg.contains(ID_SECRETO));
            assertFalse(msg.contains("LEI-0001"));
        }
    }
}
