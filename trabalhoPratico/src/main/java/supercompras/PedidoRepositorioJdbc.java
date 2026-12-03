package supercompras;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

public class PedidoRepositorioJdbc implements PedidoRepositorio {

    private static final Pattern FORMATO_COMPRADOR = Pattern.compile("[a-z0-9][a-z0-9_.-]{2,29}");

    private static final String CRIAR_TABELA_PEDIDO =
            "CREATE TABLE IF NOT EXISTS pedido (id VARCHAR(200) PRIMARY KEY, comprador_id VARCHAR(100), "
            + "mercado VARCHAR(200), protocolo VARCHAR(200), subtotal DECIMAL(19,2), frete DECIMAL(19,2), "
            + "total DECIMAL(19,2))";
    private static final String CRIAR_TABELA_ITEM =
            "CREATE TABLE IF NOT EXISTS pedido_item (pedido_id VARCHAR(200), sku VARCHAR(20), "
            + "quantidade INT, valor DECIMAL(19,2))";
    private static final String INSERIR_PEDIDO =
            "INSERT INTO pedido (id, comprador_id, mercado, protocolo, subtotal, frete, total) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?)";
    private static final String INSERIR_ITEM =
            "INSERT INTO pedido_item (pedido_id, sku, quantidade, valor) VALUES (?, ?, ?, ?)";
    private static final String BUSCAR_PEDIDOS =
            "SELECT id, comprador_id, mercado, protocolo, subtotal, frete, total "
            + "FROM pedido WHERE comprador_id = ? ORDER BY id";
    private static final String BUSCAR_ITENS =
            "SELECT sku, quantidade, valor FROM pedido_item WHERE pedido_id = ? ORDER BY sku";

    private static final String ERRO_CRIAR_ESQUEMA = "Falha ao criar o esquema de pedidos.";
    private static final String ERRO_SALVAR = "Falha ao salvar o pedido.";
    private static final String ERRO_BUSCAR = "Falha ao buscar os pedidos do comprador.";
    private static final String ERRO_LER_AUTOCOMMIT = "Falha ao ler o modo de autocommit da conexão.";
    private static final String ERRO_RESTAURAR_AUTOCOMMIT = "Falha ao restaurar o modo de autocommit da conexão.";

    @FunctionalInterface
    private interface OperacaoJdbc {
        void executar() throws SQLException;
    }

    private final Connection conexao;

    public PedidoRepositorioJdbc(Connection conexao) {
        this.conexao = Objects.requireNonNull(conexao, "conexao não pode ser nula");
        criarEsquema();
    }

    @Override
    public void salvar(Pedido pedido) {
        emTransacao(() -> {
            inserirPedido(pedido);
            inserirItens(pedido);
        }, ERRO_SALVAR);
    }

    @Override
    public List<Pedido> buscarPorComprador(String compradorId) {
        List<Pedido> pedidos = new ArrayList<>();
        if (!compradorValido(compradorId)) {
            return Collections.unmodifiableList(pedidos);
        }
        try (PreparedStatement psPedidos = conexao.prepareStatement(BUSCAR_PEDIDOS);
                PreparedStatement psItens = conexao.prepareStatement(BUSCAR_ITENS)) {
            psPedidos.setString(1, compradorId);
            try (ResultSet rs = psPedidos.executeQuery()) {
                while (rs.next()) {
                    Pedido pedido = lerPedido(rs);
                    lerItens(pedido, psItens);
                    pedidos.add(pedido);
                }
            }
        } catch (SQLException e) {
            throw new PersistenciaException(ERRO_BUSCAR, e);
        }
        return Collections.unmodifiableList(pedidos);
    }

    private void criarEsquema() {
        try (Statement s = conexao.createStatement()) {
            s.execute(CRIAR_TABELA_PEDIDO);
            s.execute(CRIAR_TABELA_ITEM);
        } catch (SQLException e) {
            throw new PersistenciaException(ERRO_CRIAR_ESQUEMA, e);
        }
    }

    private void emTransacao(OperacaoJdbc operacao, String mensagemDeErro) {
        boolean autoCommitOriginal = lerAutoCommit();
        Exception falha = null;
        try {
            conexao.setAutoCommit(false);
            operacao.executar();
            conexao.commit();
        } catch (SQLException e) {
            falha = e;
            desfazer(e);
            throw new PersistenciaException(mensagemDeErro, e);
        } catch (RuntimeException e) {
            falha = e;
            desfazer(e);
            throw e;
        } finally {
            restaurarAutoCommit(autoCommitOriginal, falha);
        }
    }

    private boolean lerAutoCommit() {
        try {
            return conexao.getAutoCommit();
        } catch (SQLException e) {
            throw new PersistenciaException(ERRO_LER_AUTOCOMMIT, e);
        }
    }

    private void desfazer(Exception falhaOriginal) {
        try {
            conexao.rollback();
        } catch (SQLException e) {
            falhaOriginal.addSuppressed(e);
        }
    }

    private void restaurarAutoCommit(boolean autoCommitOriginal, Exception falhaEmAndamento) {
        try {
            conexao.setAutoCommit(autoCommitOriginal);
        } catch (SQLException e) {
            if (falhaEmAndamento == null) {
                throw new PersistenciaException(ERRO_RESTAURAR_AUTOCOMMIT, e);
            }
            falhaEmAndamento.addSuppressed(e);
        }
    }

    private void inserirPedido(Pedido pedido) throws SQLException {
        try (PreparedStatement ps = conexao.prepareStatement(INSERIR_PEDIDO)) {
            ps.setString(1, pedido.getId());
            ps.setString(2, pedido.getCompradorId());
            ps.setString(3, pedido.getMercado());
            ps.setString(4, pedido.getProtocolo());
            ps.setBigDecimal(5, pedido.getSubtotal());
            ps.setBigDecimal(6, pedido.getFrete());
            ps.setBigDecimal(7, pedido.getTotal());
            ps.executeUpdate();
        }
    }

    private void inserirItens(Pedido pedido) throws SQLException {
        Map<String, BigDecimal> valores = pedido.getValoresPorSku();
        try (PreparedStatement ps = conexao.prepareStatement(INSERIR_ITEM)) {
            for (Map.Entry<String, Integer> item : pedido.getItens().entrySet()) {
                String sku = item.getKey();
                ps.setString(1, pedido.getId());
                ps.setString(2, sku);
                ps.setInt(3, item.getValue());
                ps.setBigDecimal(4, valores.get(sku));
                ps.executeUpdate();
            }
        }
    }

    private static Pedido lerPedido(ResultSet rs) throws SQLException {
        Pedido pedido = new Pedido();
        pedido.setId(rs.getString("id"));
        pedido.setCompradorId(rs.getString("comprador_id"));
        pedido.setMercado(rs.getString("mercado"));
        pedido.setProtocolo(rs.getString("protocolo"));
        pedido.setSubtotal(rs.getBigDecimal("subtotal"));
        pedido.setFrete(rs.getBigDecimal("frete"));
        pedido.setTotal(rs.getBigDecimal("total"));
        return pedido;
    }

    private static void lerItens(Pedido pedido, PreparedStatement psItens) throws SQLException {
        Map<String, Integer> itens = new LinkedHashMap<>();
        Map<String, BigDecimal> valores = new LinkedHashMap<>();
        psItens.setString(1, pedido.getId());
        try (ResultSet rs = psItens.executeQuery()) {
            while (rs.next()) {
                String sku = rs.getString("sku");
                itens.put(sku, rs.getInt("quantidade"));
                valores.put(sku, rs.getBigDecimal("valor"));
            }
        }
        pedido.setItens(Collections.unmodifiableMap(itens));
        pedido.setValoresPorSku(Collections.unmodifiableMap(valores));
    }

    private static boolean compradorValido(String compradorId) {
        return compradorId != null && FORMATO_COMPRADOR.matcher(compradorId).matches();
    }
}
