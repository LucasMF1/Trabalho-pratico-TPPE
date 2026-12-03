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
import java.util.stream.Collectors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.function.ThrowingRunnable;

public class CaracterizacaoPersistenciaTest {

    private static final String LEITE = "LEI-0001";
    private static final String ARROZ = "ARR-0002";
    private static final String FEIJAO = "FEI-0003";

    private static final String SQL_ESQUEMA = "create";
    private static final String SQL_INSERIR_PEDIDO = "insert into pedido";
    private static final String SQL_INSERIR_ITENS = "insert into pedido_item";
    private static final String SQL_CONSULTA = "select";
    private static final String SQL_ITENS = "pedido_item";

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

    @Test
    public void salvarEBuscarDevolveOPedido() {
        PedidoRepositorioJdbc repo = repositorioComPedidosDe("ana");

        List<Pedido> achados = repo.buscarPorComprador("ana");

        assertEquals(1, achados.size());
        Pedido p = achados.get(0);
        assertEquals("mercado", p.getMercado());
        assertEquals(Integer.valueOf(2), p.getItens().get(LEITE));
    }

    @Test
    public void getPedidosNaoAceitaAlteracao() {
        List<Pedido> pedidos = rodadaComDoisCompradores().getPedidos();
        Pedido primeiro = pedidos.get(0);

        assertImutavel(
                () -> pedidos.add(primeiro),
                () -> pedidos.remove(0),
                () -> pedidos.set(0, primeiro),
                pedidos::clear);
    }

    @Test
    public void getItensNaoAceitaAlteracao() {
        for (Pedido p : rodadaComDoisCompradores().getPedidos()) {
            Map<String, Integer> itens = p.getItens();
            Map.Entry<String, Integer> entrada = itens.entrySet().iterator().next();

            assertImutavel(
                    () -> itens.put(FEIJAO, 1),
                    () -> itens.put(LEITE, 999),
                    () -> itens.remove(LEITE),
                    () -> entrada.setValue(999),
                    itens::clear);
        }
    }

    @Test
    public void getValoresPorSkuNaoAceitaAlteracao() {
        for (Pedido p : rodadaComDoisCompradores().getPedidos()) {
            Map<String, BigDecimal> valores = p.getValoresPorSku();

            assertImutavel(
                    () -> valores.put(FEIJAO, new BigDecimal("1.00")),
                    () -> valores.put(LEITE, new BigDecimal("0.00")),
                    () -> valores.remove(LEITE),
                    valores::clear);
        }
    }

    @Test
    public void pedidoLidoDoBancoTemItensEValoresImutaveis() {
        Pedido p = repositorioComPedidosDe("ana").buscarPorComprador("ana").get(0);

        assertImutavel(
                () -> p.getItens().put(FEIJAO, 1),
                () -> p.getValoresPorSku().put(FEIJAO, new BigDecimal("1.00")));
    }

    @Test
    public void construtorNaoFechaAConexao() throws SQLException {
        repositorio();

        assertConexaoContinuaAberta();
    }

    @Test
    public void salvarEBuscarNaoFechamAConexao() throws SQLException {
        repositorioComPedidosDe("ana").buscarPorComprador("ana");

        assertConexaoContinuaAberta();
    }

    @Test
    public void falhaAoSalvarNaoFechaAConexao() throws SQLException {
        salvarAnaFalhando(repositorio(), SQL_INSERIR_ITENS);

        assertConexaoContinuaAberta();
    }

    @Test
    public void falhaAoBuscarNaoFechaAConexao() throws SQLException {
        buscarAnaFalhando(repositorioComPedidosDe("ana"), SQL_CONSULTA);

        assertConexaoContinuaAberta();
    }

    @Test
    public void construtorCriaOEsquemaEmBancoVazio() {
        List<Pedido> achados = repositorioComPedidosDe("ana").buscarPorComprador("ana");

        assertEquals(1, achados.size());
        Pedido p = achados.get(0);
        assertEquals(Integer.valueOf(2), p.getItens().get(LEITE));
        assertEquals(Integer.valueOf(1), p.getItens().get(ARROZ));
        assertEquals(new BigDecimal("4.00"), p.getValoresPorSku().get(LEITE));
        assertEquals(new BigDecimal("3.50"), p.getValoresPorSku().get(ARROZ));
    }

    @Test
    public void construtorAceitaEsquemaJaExistenteSemPerderDados() {
        repositorioComPedidosDe("ana");

        PedidoRepositorioJdbc outro = repositorio();

        assertEquals(1, outro.buscarPorComprador("ana").size());
    }

    @Test
    public void falhaAoGravarItensDesfazOPedido() {
        PedidoRepositorioJdbc repo = repositorio();

        salvarAnaFalhando(repo, SQL_INSERIR_ITENS);

        assertTrue("o pedido nao pode ficar gravado sem os itens",
                repo.buscarPorComprador("ana").isEmpty());
    }

    @Test
    public void depoisDeUmaFalhaOMesmoPedidoPodeSerSalvo() {
        PedidoRepositorioJdbc repo = repositorio();
        salvarAnaFalhando(repo, SQL_INSERIR_ITENS);

        repo.salvar(pedido("ana"));

        List<Pedido> achados = repo.buscarPorComprador("ana");
        assertEquals(1, achados.size());
        assertEquals(2, achados.get(0).getItens().size());
    }

    @Test
    public void autocommitLigadoContinuaLigadoAposSalvar() throws SQLException {
        assertAutocommitPreservado(true, false);
    }

    @Test
    public void autocommitLigadoContinuaLigadoAposFalhaAoSalvar() throws SQLException {
        assertAutocommitPreservado(true, true);
    }

    @Test
    public void autocommitDesligadoContinuaDesligadoAposSalvar() throws SQLException {
        assertAutocommitPreservado(false, false);
    }

    @Test
    public void autocommitDesligadoContinuaDesligadoAposFalhaAoSalvar() throws SQLException {
        assertAutocommitPreservado(false, true);
    }

    @Test
    public void falhaNoConstrutorViraPersistenciaException() {
        assertCausaEhSQLException(construirFalhando());
    }

    @Test
    public void falhaAoGravarPedidoViraPersistenciaException() {
        assertCausaEhSQLException(salvarAnaFalhando(repositorio(), SQL_INSERIR_PEDIDO));
    }

    @Test
    public void falhaAoGravarItensViraPersistenciaException() {
        assertCausaEhSQLException(salvarAnaFalhando(repositorio(), SQL_INSERIR_ITENS));
    }

    @Test
    public void pedidoDuplicadoViraPersistenciaException() {
        PedidoRepositorioJdbc repo = repositorioComPedidosDe("ana");

        PersistenciaException e = assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));

        assertCausaEhSQLException(e);
    }

    @Test
    public void falhaAoBuscarViraPersistenciaException() {
        assertCausaEhSQLException(buscarAnaFalhando(repositorioComPedidosDe("ana"), SQL_CONSULTA));
    }

    @Test
    public void construtorFechaTodosOsRecursos() {
        repositorio();

        assertTodosOsRecursosFechados();
    }

    @Test
    public void construtorComFalhaFechaTodosOsRecursos() {
        construirFalhando();

        assertTodosOsRecursosFechados();
    }

    @Test
    public void salvarFechaTodosOsRecursos() {
        repositorioComPedidosDe("ana");

        assertTodosOsRecursosFechados();
    }

    @Test
    public void salvarComFalhaNosItensFechaTodosOsRecursos() {
        salvarAnaFalhando(repositorio(), SQL_INSERIR_ITENS);

        assertTodosOsRecursosFechados();
    }

    @Test
    public void buscarFechaTodosOsRecursosInclusiveResultSets() {
        PedidoRepositorioJdbc repo = repositorioComPedidosDe("ana", "bia");

        repo.buscarPorComprador("ana");
        repo.buscarPorComprador("ninguem");

        assertTodosOsRecursosFechados();
    }

    @Test
    public void buscarComFalhaNaLeituraDosItensFechaTodosOsRecursos() {
        buscarAnaFalhando(repositorioComPedidosDe("ana"), SQL_ITENS);

        assertTodosOsRecursosFechados();
    }

    private static Pedido pedido(String compradorId) {
        Map<String, Integer> itens = new LinkedHashMap<>();
        itens.put(LEITE, 2);
        itens.put(ARROZ, 1);
        Map<String, BigDecimal> valores = new LinkedHashMap<>();
        valores.put(LEITE, new BigDecimal("4.00"));
        valores.put(ARROZ, new BigDecimal("3.50"));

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

    private static ResultadoRodada rodadaComDoisCompradores() {
        MercadoFake m = new MercadoFake("mercado")
                .preco(LEITE, "1.00")
                .preco(ARROZ, "2.00")
                .frete("1.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        Map<String, Integer> listaAna = new HashMap<>();
        listaAna.put(LEITE, 2);
        listaAna.put(ARROZ, 1);
        Map<String, Integer> listaBia = new HashMap<>();
        listaBia.put(LEITE, 3);
        s.receberLista("ana", listaAna);
        s.receberLista("bia", listaBia);
        ResultadoRodada r = s.fecharRodada();
        assertFalse(r.getPedidos().isEmpty());
        return r;
    }

    private PedidoRepositorioJdbc repositorio() {
        return new PedidoRepositorioJdbc(espia.conexao);
    }

    private PedidoRepositorioJdbc repositorioComPedidosDe(String... compradores) {
        PedidoRepositorioJdbc repo = repositorio();
        for (String comprador : compradores) {
            repo.salvar(pedido(comprador));
        }
        return repo;
    }

    private PersistenciaException construirFalhando() {
        espia.falharQuandoSqlContiver(SQL_ESQUEMA);
        PersistenciaException e = assertThrows(PersistenciaException.class, this::repositorio);
        espia.pararDeFalhar();
        return e;
    }

    private PersistenciaException salvarAnaFalhando(PedidoRepositorioJdbc repo, String trechoQueFalha) {
        espia.falharQuandoSqlContiver(trechoQueFalha);
        PersistenciaException e = assertThrows(PersistenciaException.class, () -> repo.salvar(pedido("ana")));
        espia.pararDeFalhar();
        return e;
    }

    private PersistenciaException buscarAnaFalhando(PedidoRepositorioJdbc repo, String trechoQueFalha) {
        espia.falharQuandoSqlContiver(trechoQueFalha);
        PersistenciaException e = assertThrows(PersistenciaException.class, () -> repo.buscarPorComprador("ana"));
        espia.pararDeFalhar();
        return e;
    }

    private void assertAutocommitPreservado(boolean autoCommit, boolean comFalha) throws SQLException {
        PedidoRepositorioJdbc repo = repositorio();
        real.setAutoCommit(autoCommit);

        if (comFalha) {
            salvarAnaFalhando(repo, SQL_INSERIR_ITENS);
        } else {
            repo.salvar(pedido("ana"));
        }

        assertEquals(autoCommit, real.getAutoCommit());
    }

    private void assertConexaoContinuaAberta() throws SQLException {
        assertFalse(espia.conexaoFoiFechada());
        assertFalse(real.isClosed());
    }

    private void assertTodosOsRecursosFechados() {
        assertTrue("o espiao deveria ter visto algum recurso JDBC", espia.quantidadeDeRecursos() > 0);
        assertEquals("recursos JDBC nao fechados", List.of(), espia.recursosAbertos());
    }

    private static void assertCausaEhSQLException(PersistenciaException e) {
        assertTrue("a causa deve ser a SQLException original, mas foi " + e.getCause(),
                e.getCause() instanceof SQLException);
    }

    private static void assertImutavel(ThrowingRunnable... tentativasDeAlteracao) {
        for (ThrowingRunnable tentativa : tentativasDeAlteracao) {
            assertThrows(UnsupportedOperationException.class, tentativa);
        }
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
                return sql == null ? tipo : tipo + "[" + sql + "]";
            }
        }

        final Connection conexao;

        private final Connection alvo;
        private final List<Recurso> recursos = new ArrayList<>();
        private String trechoQueFalha;
        private boolean conexaoFechada;

        ConexaoEspia(Connection alvo) {
            this.alvo = alvo;
            this.conexao = criarProxy(Connection.class, this::interceptarConexao);
        }

        void falharQuandoSqlContiver(String trecho) {
            trechoQueFalha = normalizar(trecho);
        }

        void pararDeFalhar() {
            trechoQueFalha = null;
        }

        boolean conexaoFoiFechada() {
            return conexaoFechada;
        }

        int quantidadeDeRecursos() {
            return recursos.size();
        }

        List<String> recursosAbertos() {
            return recursos.stream()
                    .filter(r -> !r.fechado)
                    .map(Recurso::toString)
                    .collect(Collectors.toList());
        }

        private Object interceptarConexao(Object proxy, Method metodo, Object[] args) throws Throwable {
            if (metodo.getName().equals("close")) {
                conexaoFechada = true;
            }
            Object resultado = chamar(alvo, metodo, args);
            if (!(resultado instanceof Statement)) {
                return resultado;
            }
            String sql = metodo.getName().startsWith("prepare") ? (String) args[0] : null;
            Recurso recurso = registrar(metodo.getReturnType().getSimpleName(), sql);
            return criarProxy(metodo.getReturnType(), new EspiaoDeStatement((Statement) resultado, recurso));
        }

        private Object envolverResultSet(ResultSet alvoRs, String sql) {
            Recurso recurso = registrar("ResultSet", sql);
            return criarProxy(ResultSet.class, (proxy, metodo, args) -> {
                if (metodo.getName().equals("close")) {
                    recurso.fechado = true;
                }
                return chamar(alvoRs, metodo, args);
            });
        }

        private final class EspiaoDeStatement implements InvocationHandler {
            private final Statement alvoStatement;
            private final Recurso recurso;
            private final List<String> lote = new ArrayList<>();

            EspiaoDeStatement(Statement alvoStatement, Recurso recurso) {
                this.alvoStatement = alvoStatement;
                this.recurso = recurso;
            }

            @Override
            public Object invoke(Object proxy, Method metodo, Object[] args) throws Throwable {
                String nome = metodo.getName();
                String sqlDoArgumento = args != null && args.length > 0 && args[0] instanceof String
                        ? (String) args[0] : null;
                if (nome.equals("close")) {
                    recurso.fechado = true;
                } else if (nome.equals("getConnection")) {
                    return conexao;
                } else if (nome.equals("addBatch") && sqlDoArgumento != null) {
                    lote.add(sqlDoArgumento);
                } else if (nome.equals("clearBatch")) {
                    lote.clear();
                } else if (nome.startsWith("execute")) {
                    injetarFalhaSeNecessario(sqlDoArgumento);
                }
                Object resultado = chamar(alvoStatement, metodo, args);
                return resultado instanceof ResultSet
                        ? envolverResultSet((ResultSet) resultado, recurso.sql)
                        : resultado;
            }

            private void injetarFalhaSeNecessario(String sqlDoArgumento) throws SQLException {
                if (trechoQueFalha == null) {
                    return;
                }
                List<String> executados = new ArrayList<>(lote);
                executados.add(recurso.sql);
                executados.add(sqlDoArgumento);
                for (String sql : executados) {
                    if (sql != null && normalizar(sql).contains(trechoQueFalha)) {
                        throw new SQLException("falha injetada pelo teste");
                    }
                }
            }
        }

        private Recurso registrar(String tipo, String sql) {
            Recurso recurso = new Recurso(tipo, sql);
            recursos.add(recurso);
            return recurso;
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
