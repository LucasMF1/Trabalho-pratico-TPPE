package supercompras;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.Test;

/** Testes de unidade da etapa RED do TDD para o cálculo do total da RN-05. */
public class RN05TotalMercadoTest {

    @Test
    public void consideraFreteNaEscolhaDoMercado() {
        MercadoFake menorPrecoItens = new MercadoFake("Barato nos itens")
                .preco("LEI-0001", "10.00")
                .frete("5.00");
        MercadoFake menorTotal = new MercadoFake("Menor total")
                .preco("LEI-0001", "12.00")
                .frete("0.00");

        ResultadoRodada resultado = fecharRodada(Map.of("LEI-0001", 1), menorPrecoItens, menorTotal);

        assertEquals("Menor total", resultado.getMercadoVencedor());
    }

    @Test
    public void arredondaCadaLinhaAntesDeSomar() {
        MercadoFake menorTotalArredondado = new MercadoFake("A")
                .preco("AAA-0001", "0.0149")
                .preco("BBB-0002", "0.0149");
        MercadoFake maiorTotalArredondado = new MercadoFake("B")
                .preco("AAA-0001", "0.0100")
                .preco("BBB-0002", "0.0197");

        ResultadoRodada resultado = fecharRodada(Map.of("AAA-0001", 1, "BBB-0002", 1), menorTotalArredondado, maiorTotalArredondado);

        // A: 0,01 + 0,01 = 0,02; B: 0,01 + 0,02 = 0,03.
        // Sem arredondar por linha, B parece menor: 0,0297 contra 0,0298.
        assertEquals("A", resultado.getMercadoVencedor());
    }

    @Test
    public void aplicaHalfEvenAntesDeResolverEmpate() {
        MercadoFake alfa = new MercadoFake("Alfa")
                .preco("LEI-0001", "1.005");
        MercadoFake zeta = new MercadoFake("Zeta")
                .preco("LEI-0001", "1.0049");

        ResultadoRodada resultado = fecharRodada(Map.of("LEI-0001", 1), zeta, alfa);

        // HALF_EVEN: 1,005 -> 1,00 e 1,0049 -> 1,00.
        // Os totais empatam; Alfa vence pelo nome, embora seu valor bruto seja maior.
        assertEquals("Alfa", resultado.getMercadoVencedor());
    }

    private ResultadoRodada fecharRodada(Map<String, Integer> itens, MercadoFake... mercados) {
        SistemaCompras sistema = new SistemaCompras(List.of(mercados), new RepositorioMemoria());
        sistema.receberLista("ana", itens);
        return sistema.fecharRodada();
    }
}
