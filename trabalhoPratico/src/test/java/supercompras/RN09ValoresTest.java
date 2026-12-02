package supercompras;

import static org.junit.Assert.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * RN-09: todo valor monetario exposto e BigDecimal com escala 2 (HALF_EVEN),
 * o id do pedido e protocolo + "-" + comprador e os pedidos saem ordenados por
 * comprador.
 */
public class RN09ValoresTest {

    @Test
    public void valoresExpostosTemEscalaDois() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00").frete("1.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 2));

        ResultadoRodada r = s.fecharRodada();
        Pedido p = r.getPedidos().get(0);

        assertEquals(2, p.getSubtotal().scale());
        assertEquals(2, p.getFrete().scale());
        assertEquals(2, p.getTotal().scale());
        assertEquals(2, p.getValoresPorSku().get("LEI-0001").scale());
        assertEquals(2, r.getTotalLote().scale());
    }

    @Test
    public void aplicaHalfEvenNoValorDoSku() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.005");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        BigDecimal valor = s.fecharRodada().getPedidos().get(0).getValoresPorSku().get("LEI-0001");

        // HALF_EVEN: 1,005 arredonda para 1,00 (0 e par), nao 1,01.
        assertEquals(new BigDecimal("1.00"), valor);
    }

    @Test
    public void idEhProtocoloMaisComprador() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        Pedido p = s.fecharRodada().getPedidos().get(0);

        assertEquals(p.getProtocolo() + "-ana", p.getId());
    }

    @Test
    public void pedidosVemOrdenadosPorComprador() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("caio", Map.of("LEI-0001", 1));
        s.receberLista("ana", Map.of("LEI-0001", 1));
        s.receberLista("bia", Map.of("LEI-0001", 1));

        List<Pedido> pedidos = s.fecharRodada().getPedidos();

        assertEquals("ana", pedidos.get(0).getCompradorId());
        assertEquals("bia", pedidos.get(1).getCompradorId());
        assertEquals("caio", pedidos.get(2).getCompradorId());
    }
}
