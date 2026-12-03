package supercompras;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.Test;

/** Testes RED para o desempate determinístico da RN-06. */
public class RN06DesempateTest {

    @Test
    public void escolheNomeMenorMesmoQuandoMercadoVemDepois() {
        MercadoFake zeta = mercado("Zeta");
        MercadoFake alfa = mercado("Alfa");

        ResultadoRodada resultado = fecharRodada(zeta, alfa);

        assertEquals("Alfa", resultado.getMercadoVencedor());
    }

    @Test
    public void resultadoNaoDependeDaOrdemDosMercados() {
        ResultadoRodada primeiraOrdem = fecharRodada(mercado("Zeta"), mercado("Alfa"));
        ResultadoRodada ordemInvertida = fecharRodada(mercado("Alfa"), mercado("Zeta"));

        assertEquals("Alfa", primeiraOrdem.getMercadoVencedor());
        assertEquals("Alfa", ordemInvertida.getMercadoVencedor());
    }

    private MercadoFake mercado(String nome) {
        return new MercadoFake(nome).preco("LEI-0001", "10.00").frete("0.00");
    }

    private ResultadoRodada fecharRodada(MercadoFake... mercados) {
        SistemaCompras sistema = new SistemaCompras(List.of(mercados), new RepositorioMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        return sistema.fecharRodada();
    }
}
