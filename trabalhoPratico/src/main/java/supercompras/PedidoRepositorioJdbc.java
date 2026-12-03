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

public class PedidoRepositorioJdbc implements PedidoRepositorio {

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

    private final Connection conexao;

    public PedidoRepositorioJdbc(Connection conexao) {
        this.conexao = Objects.requireNonNull(conexao, "conexao não pode ser nula");
        criarEsquema();
    }

    private void criarEsquema() {
        try (Statement s = conexao.createStatement()) {
            s.execute(CRIAR_TABELA_PEDIDO);
            s.execute(CRIAR_TABELA_ITEM);
        } catch (SQLException e) {
            throw new PersistenciaException("Falha ao criar o esquema de pedidos.", e);
        }
    }

    @Override
    public void salvar(Pedido pedido) {
        boolean autoCommitOriginal = lerAutoCommit();
        Exception falha = null;
        try {
            conexao.setAutoCommit(false);
            inserirPedido(pedido);
            inserirItens(pedido);
            conexao.commit();
        } catch (SQLException e) {
            falha = e;
            desfazer(e);
            throw new PersistenciaException("Falha ao salvar o pedido.", e);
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
            throw new PersistenciaException("Falha ao ler o modo de autocommit da conexão.", e);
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
        try (PreparedStatement ps = conexao.prepareStatement(INSERIR_ITEM)) {
            for (Map.Entry<String, Integer> item : pedido.getItens().entrySet()) {
                ps.setString(1, pedido.getId());
                ps.setString(2, item.getKey());
                ps.setInt(3, item.getValue());
                ps.setBigDecimal(4, pedido.getValoresPorSku().get(item.getKey()));
                ps.executeUpdate();
            }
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
            if (falhaEmAndamento != null) {
                falhaEmAndamento.addSuppressed(e);
            } else {
                throw new PersistenciaException("Falha ao restaurar o modo de autocommit da conexão.", e);
            }
        }
    }

    @Override
    public List<Pedido> buscarPorComprador(String compradorId) {
        List<Pedido> pedidos = new ArrayList<>();
        try (PreparedStatement psPedidos = conexao.prepareStatement(BUSCAR_PEDIDOS);
                PreparedStatement psItens = conexao.prepareStatement(BUSCAR_ITENS)) {
            psPedidos.setString(1, compradorId);
            try (ResultSet rs = psPedidos.executeQuery()) {
                while (rs.next()) {
                    pedidos.add(lerPedido(rs, psItens));
                }
            }
        } catch (SQLException e) {
            throw new PersistenciaException("Falha ao buscar os pedidos do comprador.", e);
        }
        return Collections.unmodifiableList(pedidos);
    }

    private Pedido lerPedido(ResultSet rs, PreparedStatement psItens) throws SQLException {
        Pedido p = new Pedido();
        p.setId(rs.getString("id"));
        p.setCompradorId(rs.getString("comprador_id"));
        p.setMercado(rs.getString("mercado"));
        p.setProtocolo(rs.getString("protocolo"));
        p.setSubtotal(rs.getBigDecimal("subtotal"));
        p.setFrete(rs.getBigDecimal("frete"));
        p.setTotal(rs.getBigDecimal("total"));

        Map<String, Integer> itens = new LinkedHashMap<>();
        Map<String, BigDecimal> valores = new LinkedHashMap<>();
        psItens.setString(1, p.getId());
        try (ResultSet ri = psItens.executeQuery()) {
            while (ri.next()) {
                String sku = ri.getString("sku");
                itens.put(sku, ri.getInt("quantidade"));
                valores.put(sku, ri.getBigDecimal("valor"));
            }
        }
        p.setItens(Collections.unmodifiableMap(itens));
        p.setValoresPorSku(Collections.unmodifiableMap(valores));
        return p;
    }
}
