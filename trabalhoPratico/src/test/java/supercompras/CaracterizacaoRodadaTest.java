package supercompras;

import static org.junit.Assert.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * Caracterizacao do fechamento de rodada no sistema legado. Registra o
 * comportamento atual, inclusive os defeitos, sem corrigir nada.
 */
public class CaracterizacaoRodadaTest {

    private Pedido doComprador(List<Pedido> pedidos, String id) {
        for (Pedido p : pedidos) {
            if (p.getCompradorId().equals(id)) {
                return p;
            }
        }
        return null;
    }

    @Test
    public void rodadaSimplesRetornaResultado() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00").frete("0.50");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 2));

        ResultadoRodada r = s.fecharRodada();

        assertEquals("mercado", r.getMercadoVencedor());
        assertEquals("PROTO", r.getProtocolo());
        assertEquals("ana", r.getPedidos().get(0).getCompradorId());
    }

    // RN-07: frete proporcional ao subtotal (maior resto) — ana 0,75 / bia 2,25.
    @Test
    public void divideFreteProporcionalAoSubtotal() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00").frete("3.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));
        s.receberLista("bia", Map.of("LEI-0001", 3));

        List<Pedido> pedidos = s.fecharRodada().getPedidos();

        assertEquals(0, doComprador(pedidos, "ana").getFrete().compareTo(new BigDecimal("0.75")));
        assertEquals(0, doComprador(pedidos, "bia").getFrete().compareTo(new BigDecimal("2.25")));
    }

    // RN-08: se a compra do mais barato falha, faz fail-over para o próximo.
    @Test
    public void fazFailoverQuandoCompraDoMaisBaratoFalha() {
        MercadoFake barato = new MercadoFake("a").preco("LEI-0001", "1.00");
        barato.erroCompra = new MercadoIndisponivelException("fora do ar");
        MercadoFake caro = new MercadoFake("b").preco("LEI-0001", "2.00");
        SistemaCompras s = new SistemaCompras(List.of(barato, caro), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 1));

        ResultadoRodada r = s.fecharRodada();

        assertEquals("b", r.getMercadoVencedor());
        assertEquals("PROTO", r.getProtocolo());
    }

    // Hoje o lote soma as quantidades do mesmo SKU de varios compradores.
    @Test
    public void loteSomaQuantidadesDeVariosCompradores() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00");
        SistemaCompras s = new SistemaCompras(List.of(m), new RepositorioMemoria());
        s.receberLista("ana", Map.of("LEI-0001", 2));
        s.receberLista("bia", Map.of("LEI-0001", 3));

        ResultadoRodada r = s.fecharRodada();

        assertEquals(0, doComprador(r.getPedidos(), "ana").getSubtotal().compareTo(new BigDecimal("2.00")));
        assertEquals(0, doComprador(r.getPedidos(), "bia").getSubtotal().compareTo(new BigDecimal("3.00")));
        assertEquals(0, r.getTotalLote().compareTo(new BigDecimal("5.00")));
    }
}
