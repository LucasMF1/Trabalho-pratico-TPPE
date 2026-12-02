package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class RN11SegurancaTest {

    private static final AtomicInteger SEQUENCIA = new AtomicInteger();

    private static final String MERCADO_MALICIOSO = "Super D'Avila\"; DROP TABLE pedido; --";
    private static final String PROTOCOLO_MALICIOSO = "P'1'); DELETE FROM pedido_item; --";

    private Connection conexao;
    private PedidoRepositorioJdbc repo;

    private final List<LogRecord> registros = new ArrayList<>();
    private final Handler capturador = new Handler() {
        @Override public void publish(LogRecord registro) { registros.add(registro); }
        @Override public void flush() { }
        @Override public void close() { }
    };
    private final Logger raiz = Logger.getLogger("");

    @Before
    public void abrirBancoECapturarLogs() throws Exception {
        conexao = DriverManager.getConnection("jdbc:h2:mem:rn11-" + SEQUENCIA.incrementAndGet());
        repo = new PedidoRepositorioJdbc(conexao);
        raiz.addHandler(capturador);
    }

    @After
    public void fecharBancoELiberarLogs() throws Exception {
        raiz.removeHandler(capturador);
        conexao.close();
    }

    @Test
    public void mercadoEProtocoloComAspasESqlVoltamIdenticos() {
        repo.salvar(pedido("ana", MERCADO_MALICIOSO, PROTOCOLO_MALICIOSO));

        List<Pedido> achados = repo.buscarPorComprador("ana");

        assertEquals(1, achados.size());
        Pedido p = achados.get(0);
        assertEquals(MERCADO_MALICIOSO, p.getMercado());
        assertEquals(PROTOCOLO_MALICIOSO, p.getProtocolo());
        assertEquals(PROTOCOLO_MALICIOSO + "-ana", p.getId());
        assertEquals(Integer.valueOf(2), p.getItens().get("LEI-0001"));
        assertEquals(new BigDecimal("2.00"), p.getValoresPorSku().get("LEI-0001"));
    }

    @Test
    public void mercadoEProtocoloLongosVoltamIdenticos() {
        String mercadoLongo = "M'".repeat(300);
        String protocoloLongo = "P".repeat(300);
        repo.salvar(pedido("ana", mercadoLongo, protocoloLongo));

        List<Pedido> achados = repo.buscarPorComprador("ana");

        assertEquals(1, achados.size());
        assertEquals(mercadoLongo, achados.get(0).getMercado());
        assertEquals(protocoloLongo, achados.get(0).getProtocolo());
    }

    @Test
    public void buscaComInjecaoNaoDevolvePedidosDeOutros() {
        salvarAnaEBia();

        assertTrue(buscarHostil("x' OR '1'='1").isEmpty());
        assertTrue(buscarHostil("ana' OR comprador_id <> 'ana").isEmpty());
    }

    @Test
    public void buscaComInjecaoNaoAlteraOBanco() {
        salvarAnaEBia();

        buscarHostil("ana'; DELETE FROM pedido; --");
        buscarHostil("ana'; DROP TABLE pedido_item; --");

        assertEquals(1, repo.buscarPorComprador("ana").size());
        assertEquals(1, repo.buscarPorComprador("bia").size());
        assertEquals(1, repo.buscarPorComprador("ana").get(0).getItens().size());
    }

    @Test
    public void buscaComIdNuloNaoDevolvePedidos() {
        salvarAnaEBia();

        assertTrue(buscarHostil(null).isEmpty());
    }

    @Test
    public void buscaComIdForaDoFormatoNaoDevolvePedidoMesmoQueExista() {
        repo.salvar(pedido("ANA", "mercado", "PROTO"));
        repo.salvar(pedido("ana\n", "mercado", "PROTO2"));

        assertTrue(buscarHostil("ANA").isEmpty());
        assertTrue(buscarHostil("ana\n").isEmpty());
        assertTrue(buscarHostil("").isEmpty());
    }

    @Test
    public void logNaoTemQuebraDeLinhaNemNomeBrutoDeMercadoHostil() {
        String marcador = "FORJADO";
        Mercado hostil = new Mercado() {
            @Override public String nome() { return "Mau\nSEVERE: " + marcador; }
            @Override public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens)
                    throws MercadoIndisponivelException {
                throw new MercadoIndisponivelException("fora do ar\r\nSEVERE: " + marcador);
            }
            @Override public BigDecimal frete(Map<String, Integer> itens) { return BigDecimal.ZERO; }
            @Override public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precos) {
                return "NUNCA";
            }
        };
        MercadoFake bom = new MercadoFake("bom").preco("LEI-0001", "1.00");
        SistemaCompras sistema = new SistemaCompras(List.of(hostil, bom), new RepositorioMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 1));

        sistema.fecharRodada();

        SimpleFormatter formatador = new SimpleFormatter();
        for (LogRecord r : registros) {
            String mensagem = formatador.formatMessage(r);
            assertFalse("log com quebra de linha: " + mensagem, mensagem.matches("(?s).*[\\r\\n\\u0085\\u2028\\u2029].*"));
            assertFalse("log com valor externo bruto: " + mensagem, mensagem.contains(marcador));
        }
    }

    private List<Pedido> buscarHostil(String id) {
        try {
            return repo.buscarPorComprador(id);
        } catch (EntradaInvalidaException e) {
            return List.of();
        }
    }

    private void salvarAnaEBia() {
        repo.salvar(pedido("ana", "mercado", "PROTO"));
        repo.salvar(pedido("bia", "mercado", "PROTO"));
    }

    private static Pedido pedido(String compradorId, String mercado, String protocolo) {
        Pedido p = new Pedido();
        p.setId(protocolo + "-" + compradorId);
        p.setCompradorId(compradorId);
        p.setMercado(mercado);
        p.setProtocolo(protocolo);
        p.setItens(Map.of("LEI-0001", 2));
        p.setValoresPorSku(Map.of("LEI-0001", new BigDecimal("2.00")));
        p.setSubtotal(new BigDecimal("2.00"));
        p.setFrete(new BigDecimal("0.00"));
        p.setTotal(new BigDecimal("2.00"));
        return p;
    }
}
