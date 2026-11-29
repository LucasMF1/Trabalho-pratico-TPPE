package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.Test;

public class LoteTest {

    @Test
    public void cotacaoRecebeLoteConsolidadoEImutavel() {
        MercadoFake mercado = new MercadoFake("mercado")
                .preco("LEI-0001", "1.00")
                .preco("ARR-0002", "2.00");
        SistemaCompras sistema = new SistemaCompras(List.of(mercado), new RepositorioMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        sistema.receberLista("bia", Map.of("LEI-0001", 3, "ARR-0002", 1));

        sistema.fecharRodada();

        Map<String, Integer> lote = mercado.loteRecebidoNaCotacao;
        assertEquals(Map.of("LEI-0001", 5, "ARR-0002", 1), lote);
        assertThrows(UnsupportedOperationException.class, () -> lote.put("LEI-0001", 99));
    }
}
