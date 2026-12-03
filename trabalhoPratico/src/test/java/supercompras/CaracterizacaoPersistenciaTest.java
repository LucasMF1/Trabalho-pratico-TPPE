package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;


public class CaracterizacaoPersistenciaTest {

    private Pedido pedidoDeAna() {
        Pedido p = new Pedido();
        p.setId("PROTO-ana");
        p.setCompradorId("ana");
        p.setMercado("mercado");
        p.setProtocolo("PROTO");
        p.setItens(Map.of("LEI-0001", 2));
        p.setValoresPorSku(Map.of("LEI-0001", new BigDecimal("2.00")));
        p.setSubtotal(new BigDecimal("2.00"));
        p.setFrete(new BigDecimal("0.00"));
        p.setTotal(new BigDecimal("2.00"));
        return p;
    }

    @Test
    public void salvarEBuscarDevolveOPedido() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:h2:mem:carac;DB_CLOSE_DELAY=-1")) {
            PedidoRepositorioJdbc repo = new PedidoRepositorioJdbc(c);
            repo.salvar(pedidoDeAna());

            List<Pedido> achados = repo.buscarPorComprador("ana");

            assertEquals(1, achados.size());
            Pedido p = achados.get(0);
            assertEquals("mercado", p.getMercado());
            assertEquals(Integer.valueOf(2), p.getItens().get("LEI-0001"));
        }
    }

    private static final AtomicInteger BANCOS = new AtomicInteger();

    private Connection real;
    private ConexaoEspia espia;

    @Before
    public void abrirBancoNovo() throws SQLException {
        real = DriverManager.getConnection("jdbc:h2:mem:rn12_" + BANCOS.incrementAndGet());
        espia = new ConexaoEspia(real);
    }

    @After
    public void fecharBanco() throws SQLException {
        real.close();
    }

    /** Pedido com dois itens, em mapas mutaveis. */
    private static Pedido pedido(String compradorId) {
        Map<String, Integer> itens = new LinkedHashMap<>();
        itens.put("LEI-0001", 2);
        itens.put("ARR-0002", 1);
        Map<String, BigDecimal> valores = new LinkedHashMap<>();
        valores.put("LEI-0001", new BigDecimal("4.00"));
        valores.put("ARR-0002", new BigDecimal("3.50"));

        Pedido p = new Pedido();
        p.setId("PROTO-" + compradorId);
        p.setCompradorId(compradorId);
        p.setMercado("mercado");
        p.setProtocolo("PROTO");
        p.setItens(itens);
        p.setValoresPorSku(valores);
        p.setSubtotal(new BigDecimal("7.50"));
        p.setFrete(new BigDecimal("1.00"));
        p.setTotal(new BigDecimal("8.50"));
        return p;
    }

    private PedidoRepositorioJdbc repositorio() {
        return new PedidoRepositorioJdbc(espia.conexao);
    }

    /** Fecha uma rodada com listas em HashMap (mutavel), para o sistema nao poder devolver o mapa recebido. */
    private static ResultadoRodada rodadaComDoisCompradores() {
        MercadoFake m = new MercadoFake("mercado")
                .preco("LEI-0001", "1.00")
                .preco("ARR-0002", "2.00")
                .frete("1.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        Map<String, Integer> listaAna = new HashMap<>();
        listaAna.put("LEI-0001", 2);
        listaAna.put("ARR-0002", 1);
        Map<String, Integer> listaBia = new HashMap<>();
        listaBia.put("LEI-0001", 3);
        s.receberLista("ana", listaAna);
        s.receberLista("bia", listaBia);
        ResultadoRodada r = s.fecharRodada();
        assertFalse(r.getPedidos().isEmpty());
        return r;
    }

    private void assertTodosOsRecursosFechados() {
        assertTrue("o espiao deveria ter visto algum recurso JDBC", espia.quantidadeDeRecursos() > 0);
        assertEquals("recursos JDBC nao fechados", List.of(), espia.recursosAbertos());
    }

    private static void assertCausaEhSQLException(PersistenciaException e) {
        assertTrue("a causa deve ser a SQLException original, mas foi " + e.getCause(),
                e.getCause() instanceof SQLException);
    }


    @Test
    public void getPedidosNaoAceitaAlteracao() {
        List<Pedido> pedidos = rodadaComDoisCompradores().getPedidos();

        assertThrows(UnsupportedOperationException.class, () -> pedidos.add(pedidos.get(0)));
        assertThrows(UnsupportedOperationException.class, () -> pedidos.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> pedidos.set(0, pedidos.get(0)));
        assertThrows(UnsupportedOperationException.class, pedidos::clear);
    }

    @Test
    public void getItensNaoAceitaAlteracao() {
        for (Pedido p : rodadaComDoisCompradores().getPedidos()) {
            Map<String, Integer> itens = p.getItens();
            Map.Entry<String, Integer> entrada = itens.entrySet().iterator().next();

            assertThrows(UnsupportedOperationException.class, () -> itens.put("FEI-0003", 1));
            assertThrows(UnsupportedOperationException.class, () -> itens.put("LEI-0001", 999));
            assertThrows(UnsupportedOperationException.class, () -> itens.remove("LEI-0001"));
            assertThrows(UnsupportedOperationException.class, () -> entrada.setValue(999));
            assertThrows(UnsupportedOperationException.class, itens::clear);
        }
    }

    @Test
    public void getValoresPorSkuNaoAceitaAlteracao() {
        for (Pedido p : rodadaComDoisCompradores().getPedidos()) {
            Map<String, BigDecimal> valores = p.getValoresPorSku();

            assertThrows(UnsupportedOperationException.class,
                    () -> valores.put("FEI-0003", new BigDecimal("1.00")));
            assertThrows(UnsupportedOperationException.class,
                    () -> valores.put("LEI-0001", new BigDecimal("0.00")));
            assertThrows(UnsupportedOperationException.class, () -> valores.remove("LEI-0001"));
            assertThrows(UnsupportedOperationException.class, valores::clear);
        }
    }

    @Test
    public void pedidoLidoDoBancoTemItensEValoresImutaveis() {
        PedidoRepositorioJdbc repo = repositorio();
        repo.salvar(pedido("ana"));

        Pedido p = repo.buscarPorComprador("ana").get(0);

        assertThrows(UnsupportedOperationException.class, () -> p.getItens().put("FEI-0003", 1));
        assertThrows(UnsupportedOperationException.class,
                () -> p.getValoresPorSku().put("FEI-0003", new BigDecimal("1.00")));
    }


    @Test
    public void construtorNaoFechaAConexao() throws SQLException {
        repositorio();

        assertFalse(espia.conexaoFoiFechada());
        assertFalse(real.isClosed());
    }

    @Test
    public void salvarEBuscarNaoFechamAConexao() throws SQLException {
        PedidoRepositorioJdbc repo = repositorio();
        repo.salvar(pedido("ana"));
        repo.buscarPorComprador("ana");

        assertFalse(espia.conexaoFoiFechada());
        assertFalse(real.isClosed());
    }

    @Test
    public void falhaAoSalvarNaoFechaAConexao() throws SQLException {
        PedidoRepositorioJdbc repo = repositorio();
        espia.falharQuandoSqlContiver("insert into pedido_item");

        assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));

        assertFalse(espia.conexaoFoiFechada());
        assertFalse(real.isClosed());
    }

    @Test
    public void falhaAoBuscarNaoFechaAConexao() throws SQLException {
        PedidoRepositorioJdbc repo = repositorio();
        repo.salvar(pedido("ana"));
        espia.falharQuandoSqlContiver("select");

        assertThrows(PersistenciaException.class, () -> repo.buscarPorComprador("ana"));

        assertFalse(espia.conexaoFoiFechada());
        assertFalse(real.isClosed());
    }


    @Test
    public void construtorCriaOEsquemaEmBancoVazio() {
        PedidoRepositorioJdbc repo = repositorio();
        repo.salvar(pedido("ana"));

        List<Pedido> achados = repo.buscarPorComprador("ana");

        assertEquals(1, achados.size());
        Pedido p = achados.get(0);
        assertEquals(Integer.valueOf(2), p.getItens().get("LEI-0001"));
        assertEquals(Integer.valueOf(1), p.getItens().get("ARR-0002"));
        assertEquals(new BigDecimal("4.00"), p.getValoresPorSku().get("LEI-0001"));
        assertEquals(new BigDecimal("3.50"), p.getValoresPorSku().get("ARR-0002"));
    }

    @Test
    public void construtorAceitaEsquemaJaExistenteSemPerderDados() {
        repositorio().salvar(pedido("ana"));

        PedidoRepositorioJdbc outro = repositorio();

        assertEquals(1, outro.buscarPorComprador("ana").size());
    }


    @Test
    public void falhaAoGravarItensDesfazOPedido() {
        PedidoRepositorioJdbc repo = repositorio();
        espia.falharQuandoSqlContiver("insert into pedido_item");

        assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));
        espia.pararDeFalhar();

        assertTrue("o pedido nao pode ficar gravado sem os itens",
                repo.buscarPorComprador("ana").isEmpty());
    }

    @Test
    public void depoisDeUmaFalhaOMesmoPedidoPodeSerSalvo() {
        PedidoRepositorioJdbc repo = repositorio();
        espia.falharQuandoSqlContiver("insert into pedido_item");
        assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));
        espia.pararDeFalhar();

        repo.salvar(pedido("ana"));

        List<Pedido> achados = repo.buscarPorComprador("ana");
        assertEquals(1, achados.size());
        assertEquals(2, achados.get(0).getItens().size());
    }


    @Test
    public void autocommitLigadoContinuaLigadoAposSalvar() throws SQLException {
        PedidoRepositorioJdbc repo = repositorio();
        real.setAutoCommit(true);

        repo.salvar(pedido("ana"));

        assertTrue(real.getAutoCommit());
    }

    @Test
    public void autocommitLigadoContinuaLigadoAposFalhaAoSalvar() throws SQLException {
        PedidoRepositorioJdbc repo = repositorio();
        real.setAutoCommit(true);
        espia.falharQuandoSqlContiver("insert into pedido_item");

        assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));

        assertTrue(real.getAutoCommit());
    }

    @Test
    public void autocommitDesligadoContinuaDesligadoAposSalvar() throws SQLException {
        PedidoRepositorioJdbc repo = repositorio();
        real.setAutoCommit(false);

        repo.salvar(pedido("ana"));

        assertFalse(real.getAutoCommit());
    }

    @Test
    public void autocommitDesligadoContinuaDesligadoAposFalhaAoSalvar() throws SQLException {
        PedidoRepositorioJdbc repo = repositorio();
        real.setAutoCommit(false);
        espia.falharQuandoSqlContiver("insert into pedido_item");

        assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));

        assertFalse(real.getAutoCommit());
    }


    @Test
    public void falhaNoConstrutorViraPersistenciaException() {
        espia.falharQuandoSqlContiver("create");

        PersistenciaException e = assertThrows(PersistenciaException.class, this::repositorio);

        assertCausaEhSQLException(e);
    }

    @Test
    public void falhaAoGravarPedidoViraPersistenciaException() {
        PedidoRepositorioJdbc repo = repositorio();
        espia.falharQuandoSqlContiver("insert into pedido");

        PersistenciaException e = assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));

        assertCausaEhSQLException(e);
    }

    @Test
    public void falhaAoGravarItensViraPersistenciaException() {
        PedidoRepositorioJdbc repo = repositorio();
        espia.falharQuandoSqlContiver("insert into pedido_item");

        PersistenciaException e = assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));

        assertCausaEhSQLException(e);
    }

    @Test
    public void pedidoDuplicadoViraPersistenciaException() {
        PedidoRepositorioJdbc repo = repositorio();
        repo.salvar(pedido("ana"));

        PersistenciaException e = assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));

        assertCausaEhSQLException(e);
    }

    @Test
    public void falhaAoBuscarViraPersistenciaException() {
        PedidoRepositorioJdbc repo = repositorio();
        repo.salvar(pedido("ana"));
        espia.falharQuandoSqlContiver("select");

        PersistenciaException e = assertThrows(PersistenciaException.class,
                () -> repo.buscarPorComprador("ana"));

        assertCausaEhSQLException(e);
    }


    @Test
    public void construtorFechaTodosOsRecursos() {
        repositorio();

        assertTodosOsRecursosFechados();
    }

    @Test
    public void construtorComFalhaFechaTodosOsRecursos() {
        espia.falharQuandoSqlContiver("create");

        assertThrows(PersistenciaException.class, this::repositorio);

        assertTodosOsRecursosFechados();
    }

    @Test
    public void salvarFechaTodosOsRecursos() {
        PedidoRepositorioJdbc repo = repositorio();

        repo.salvar(pedido("ana"));

        assertTodosOsRecursosFechados();
    }

    @Test
    public void salvarComFalhaNosItensFechaTodosOsRecursos() {
        PedidoRepositorioJdbc repo = repositorio();
        espia.falharQuandoSqlContiver("insert into pedido_item");

        assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));

        assertTodosOsRecursosFechados();
    }

    @Test
    public void buscarFechaTodosOsRecursosInclusiveResultSets() {
        PedidoRepositorioJdbc repo = repositorio();
        repo.salvar(pedido("ana"));
        repo.salvar(pedido("bia"));

        repo.buscarPorComprador("ana");
        repo.buscarPorComprador("ninguem");

        assertTodosOsRecursosFechados();
    }

    @Test
    public void buscarComFalhaNaLeituraDosItensFechaTodosOsRecursos() {
        PedidoRepositorioJdbc repo = repositorio();
        repo.salvar(pedido("ana"));
        espia.falharQuandoSqlContiver("pedido_item");

        assertThrows(PersistenciaException.class, () -> repo.buscarPorComprador("ana"));

        assertTodosOsRecursosFechados();
    }

    private static final class ConexaoEspia {

        private static final class Recurso {
            final String tipo;
            final String sql;
            boolean fechado;

            Recurso(String tipo, String sql) {
                this.tipo = tipo;
                this.sql = sql;
            }

            @Override
            public String toString() {
                return tipo + (sql == null ? "" : "[" + sql + "]");
            }
        }

        private final Connection alvo;
        private final List<Recurso> recursos = new ArrayList<>();
        private String trechoQueFalha;
        private int fechamentosDaConexao;

        final Connection conexao;

        ConexaoEspia(Connection alvo) {
            this.alvo = alvo;
            this.conexao = criarProxy(Connection.class, this::interceptarConexao);
        }

        /** A partir de agora, todo SQL executado que contenha o trecho lanca SQLException. */
        void falharQuandoSqlContiver(String trecho) {
            this.trechoQueFalha = normalizar(trecho);
        }

        void pararDeFalhar() {
            this.trechoQueFalha = null;
        }

        boolean conexaoFoiFechada() {
            return fechamentosDaConexao > 0;
        }

        int quantidadeDeRecursos() {
            return recursos.size();
        }

        List<String> recursosAbertos() {
            List<String> abertos = new ArrayList<>();
            for (Recurso r : recursos) {
                if (!r.fechado) {
                    abertos.add(r.toString());
                }
            }
            return abertos;
        }

        private Object interceptarConexao(Object proxy, Method metodo, Object[] args) throws Throwable {
            if (metodo.getName().equals("close")) {
                fechamentosDaConexao++;
            }
            Object resultado = chamar(alvo, metodo, args);
            if (resultado instanceof Statement) {
                String sql = metodo.getName().startsWith("prepare") ? (String) args[0] : null;
                Recurso recurso = registrar(metodo.getReturnType().getSimpleName(), sql);
                return criarProxy(metodo.getReturnType(),
                        new EspiaoDeStatement((Statement) resultado, recurso, sql));
            }
            return resultado;
        }

        private final class EspiaoDeStatement implements InvocationHandler {
            private final Statement alvoStatement;
            private final Recurso recurso;
            private final String sqlPreparado;
            private final List<String> lote = new ArrayList<>();

            EspiaoDeStatement(Statement alvoStatement, Recurso recurso, String sqlPreparado) {
                this.alvoStatement = alvoStatement;
                this.recurso = recurso;
                this.sqlPreparado = sqlPreparado;
            }

            @Override
            public Object invoke(Object proxy, Method metodo, Object[] args) throws Throwable {
                String nome = metodo.getName();
                if (nome.equals("close")) {
                    recurso.fechado = true;
                } else if (nome.equals("getConnection")) {
                    return conexao;
                } else if (nome.equals("addBatch") && args != null && args.length == 1
                        && args[0] instanceof String) {
                    lote.add((String) args[0]);
                } else if (nome.equals("clearBatch")) {
                    lote.clear();
                } else if (nome.startsWith("execute")) {
                    injetarFalhaSeNecessario(args);
                }
                Object resultado = chamar(alvoStatement, metodo, args);
                if (resultado instanceof ResultSet) {
                    Recurso rs = registrar("ResultSet", recurso.sql);
                    ResultSet alvoRs = (ResultSet) resultado;
                    return criarProxy(ResultSet.class, (p, m, a) -> {
                        if (m.getName().equals("close")) {
                            rs.fechado = true;
                        }
                        return chamar(alvoRs, m, a);
                    });
                }
                return resultado;
            }

            private void injetarFalhaSeNecessario(Object[] args) throws SQLException {
                if (trechoQueFalha == null) {
                    return;
                }
                List<String> executados = new ArrayList<>(lote);
                if (sqlPreparado != null) {
                    executados.add(sqlPreparado);
                }
                if (args != null && args.length > 0 && args[0] instanceof String) {
                    executados.add((String) args[0]);
                }
                for (String sql : executados) {
                    if (normalizar(sql).contains(trechoQueFalha)) {
                        throw new SQLException("falha injetada pelo teste");
                    }
                }
            }
        }

        private Recurso registrar(String tipo, String sql) {
            Recurso r = new Recurso(tipo, sql);
            recursos.add(r);
            return r;
        }

        private static <T> T criarProxy(Class<T> tipo, InvocationHandler handler) {
            return tipo.cast(Proxy.newProxyInstance(
                    ConexaoEspia.class.getClassLoader(), new Class<?>[] {tipo}, handler));
        }

        private static Object chamar(Object alvo, Method metodo, Object[] args) throws Throwable {
            try {
                return metodo.invoke(alvo, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }

        
        private static String normalizar(String sql) {
            return sql.toLowerCase(Locale.ROOT).replace("\"", "").replace("`", "").replaceAll("\\s+", " ");
        }
    }
}
