package supercompras;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public class PedidoRepositorioJdbc implements PedidoRepositorio {

    private static final Pattern FORMATO_COMPRADOR = Pattern.compile("[a-z0-9][a-z0-9_.-]{2,29}");

    private static final String CRIAR_TABELA_PEDIDO = "CREATE TABLE IF NOT EXISTS pedido ("
            + "id VARCHAR PRIMARY KEY, comprador_id VARCHAR, mercado VARCHAR, protocolo VARCHAR, "
            + "subtotal DECIMAL(19,2), frete DECIMAL(19,2), total DECIMAL(19,2))";
    private static final String CRIAR_TABELA_ITEM = "CREATE TABLE IF NOT EXISTS pedido_item ("
            + "pedido_id VARCHAR, sku VARCHAR(20), quantidade INT, valor DECIMAL(19,2))";
    private static final String INSERIR_PEDIDO = "INSERT INTO pedido VALUES (?, ?, ?, ?, ?, ?, ?)";
    private static final String INSERIR_ITEM = "INSERT INTO pedido_item VALUES (?, ?, ?, ?)";
    private static final String BUSCAR_PEDIDOS = "SELECT * FROM pedido WHERE comprador_id = ?";
    private static final String BUSCAR_ITENS = "SELECT * FROM pedido_item WHERE pedido_id = ?";

    private final Connection conexao;

    public PedidoRepositorioJdbc(Connection conexao) {
        this.conexao = conexao;
        try {
            Statement s = conexao.createStatement();
            s.execute(CRIAR_TABELA_PEDIDO);
            s.execute(CRIAR_TABELA_ITEM);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void salvar(Pedido p) {
        try {
            inserirPedido(p);
            inserirItens(p);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    @Override
    public List<Pedido> buscarPorComprador(String compradorId) {
        List<Pedido> r = new ArrayList<>();
        if (!compradorValido(compradorId)) {
            return r;
        }
        try {
            PreparedStatement s = conexao.prepareStatement(BUSCAR_PEDIDOS);
            s.setString(1, compradorId);
            ResultSet rs = s.executeQuery();
            while (rs.next()) {
                Pedido p = lerPedido(rs);
                carregarItens(p);
                r.add(p);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return r;
    }

    private static boolean compradorValido(String compradorId) {
        return compradorId != null && FORMATO_COMPRADOR.matcher(compradorId).matches();
    }

    private void inserirPedido(Pedido p) throws SQLException {
        PreparedStatement s = conexao.prepareStatement(INSERIR_PEDIDO);
        s.setString(1, p.getId());
        s.setString(2, p.getCompradorId());
        s.setString(3, p.getMercado());
        s.setString(4, p.getProtocolo());
        s.setBigDecimal(5, p.getSubtotal());
        s.setBigDecimal(6, p.getFrete());
        s.setBigDecimal(7, p.getTotal());
        s.executeUpdate();
    }

    private void inserirItens(Pedido p) throws SQLException {
        PreparedStatement s = conexao.prepareStatement(INSERIR_ITEM);
        for (Map.Entry<String, Integer> item : p.getItens().entrySet()) {
            s.setString(1, p.getId());
            s.setString(2, item.getKey());
            s.setInt(3, item.getValue());
            s.setBigDecimal(4, p.getValoresPorSku().get(item.getKey()));
            s.executeUpdate();
        }
    }

    private static Pedido lerPedido(ResultSet rs) throws SQLException {
        Pedido p = new Pedido();
        p.setId(rs.getString("id"));
        p.setCompradorId(rs.getString("comprador_id"));
        p.setMercado(rs.getString("mercado"));
        p.setProtocolo(rs.getString("protocolo"));
        p.setSubtotal(rs.getBigDecimal("subtotal"));
        p.setFrete(rs.getBigDecimal("frete"));
        p.setTotal(rs.getBigDecimal("total"));
        return p;
    }

    private void carregarItens(Pedido p) throws SQLException {
        PreparedStatement s = conexao.prepareStatement(BUSCAR_ITENS);
        s.setString(1, p.getId());
        ResultSet ri = s.executeQuery();
        while (ri.next()) {
            p.getItens().put(ri.getString("sku"), ri.getInt("quantidade"));
            p.getValoresPorSku().put(ri.getString("sku"), ri.getBigDecimal("valor"));
        }
    }
}
