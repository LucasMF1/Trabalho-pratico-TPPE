package supercompras;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.Test;

public class CotacaoTest {

    @Test
    public void mercadoComSkuAusenteNaoRecebeTentativaDeCompra() {
        MercadoFake incompleto = new MercadoFake("incompleto").preco("LEI-0001", "1.00");
        MercadoFake completo = new MercadoFake("completo")
                .preco("LEI-0001", "1.00")
                .preco("ARR-0002", "2.00");
        SistemaCompras sistema = new SistemaCompras(List.of(incompleto, completo), new RepositorioMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        sistema.receberLista("bia", Map.of("LEI-0001", 3, "ARR-0002", 1));

        ResultadoRodada resultado = sistema.fecharRodada();

        assertEquals(0, incompleto.tentativasCompra);
        assertEquals(1, completo.tentativasCompra);
        assertEquals("completo", resultado.getMercadoVencedor());
    }
}
