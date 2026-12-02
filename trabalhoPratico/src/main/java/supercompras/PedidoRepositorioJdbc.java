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

    Connection c;

    public PedidoRepositorioJdbc(Connection c) {
        this.c = c;
        try {
            Statement s = c.createStatement();
            s.execute("CREATE TABLE IF NOT EXISTS pedido (id VARCHAR PRIMARY KEY, comprador_id VARCHAR, "
                    + "mercado VARCHAR, protocolo VARCHAR, subtotal DECIMAL(19,2), frete DECIMAL(19,2), total DECIMAL(19,2))");
            s.execute("CREATE TABLE IF NOT EXISTS pedido_item (pedido_id VARCHAR, sku VARCHAR(20), "
                    + "quantidade INT, valor DECIMAL(19,2))");
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void salvar(Pedido p) {
        try {
            PreparedStatement s = c.prepareStatement("INSERT INTO pedido VALUES (?, ?, ?, ?, ?, ?, ?)");
            s.setString(1, p.getId());
            s.setString(2, p.getCompradorId());
            s.setString(3, p.getMercado());
            s.setString(4, p.getProtocolo());
            s.setBigDecimal(5, p.getSubtotal());
            s.setBigDecimal(6, p.getFrete());
            s.setBigDecimal(7, p.getTotal());
            s.executeUpdate();
            PreparedStatement si = c.prepareStatement("INSERT INTO pedido_item VALUES (?, ?, ?, ?)");
            for (Map.Entry<String, Integer> e : p.getItens().entrySet()) {
                si.setString(1, p.getId());
                si.setString(2, e.getKey());
                si.setInt(3, e.getValue());
                si.setBigDecimal(4, p.getValoresPorSku().get(e.getKey()));
                si.executeUpdate();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public List<Pedido> buscarPorComprador(String compradorId) {
        List<Pedido> r = new ArrayList<>();
        if (compradorId == null || !FORMATO_COMPRADOR.matcher(compradorId).matches()) {
            return r;
        }
        try {
            PreparedStatement s = c.prepareStatement("SELECT * FROM pedido WHERE comprador_id = ?");
            s.setString(1, compradorId);
            ResultSet rs = s.executeQuery();
            while (rs.next()) {
                Pedido p = new Pedido();
                p.setId(rs.getString("id"));
                p.setCompradorId(rs.getString("comprador_id"));
                p.setMercado(rs.getString("mercado"));
                p.setProtocolo(rs.getString("protocolo"));
                p.setSubtotal(rs.getBigDecimal("subtotal"));
                p.setFrete(rs.getBigDecimal("frete"));
                p.setTotal(rs.getBigDecimal("total"));
                PreparedStatement s2 = c.prepareStatement("SELECT * FROM pedido_item WHERE pedido_id = ?");
                s2.setString(1, p.getId());
                ResultSet ri = s2.executeQuery();
                while (ri.next()) {
                    p.getItens().put(ri.getString("sku"), ri.getInt("quantidade"));
                    p.getValoresPorSku().put(ri.getString("sku"), ri.getBigDecimal("valor"));
                }
                r.add(p);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return r;
    }
}
