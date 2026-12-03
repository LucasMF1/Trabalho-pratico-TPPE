package supercompras;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.Test;

public class RN05RN06BordasTest {

    @Test
    public void arredondaOFreteEmHalfEvenAntesDeSomar() {
        // Alfa: 1,00 + frete 0,005 -> 0,00 (HALF_EVEN) = 1,00
        // Zeta: 1,00 + frete 0,00 = 1,00 -> empate, vence Alfa
        MercadoFake zeta = new MercadoFake("Zeta").preco("LEI-0001", "1.00").frete("0.00");
        MercadoFake alfa = new MercadoFake("Alfa").preco("LEI-0001", "1.00").frete("0.005");

        assertEquals("Alfa", fechar(zeta, alfa).getMercadoVencedor());
    }

    @Test
    public void desempateComTresMercadosIndependeDaOrdem() {
        List<List<String>> permutacoes = List.of(
                List.of("B", "C", "A"), List.of("C", "B", "A"), List.of("A", "B", "C"),
                List.of("A", "C", "B"), List.of("B", "A", "C"), List.of("C", "A", "B"));
        for (List<String> ordem : permutacoes) {
            MercadoFake[] mercados = ordem.stream()
                    .map(n -> new MercadoFake(n).preco("LEI-0001", "5.00").frete("1.00"))
                    .toArray(MercadoFake[]::new);

            assertEquals("ordem " + ordem, "A", fechar(mercados).getMercadoVencedor());
        }
    }

    @Test
    public void desempateUsaCompareToSensivelAMaiusculas() {
        MercadoFake minusculo = new MercadoFake("alfa").preco("LEI-0001", "5.00");
        MercadoFake maiusculo = new MercadoFake("Zeta").preco("LEI-0001", "5.00");

        assertEquals("Zeta", fechar(minusculo, maiusculo).getMercadoVencedor());
    }

    @Test
    public void mercadoDesqualificadoNaoVenceODesempatePeloNome() {
        MercadoFake semPreco = new MercadoFake("Alfa"); // sem preço: desqualificado
        MercadoFake valido = new MercadoFake("Zeta").preco("LEI-0001", "5.00");

        assertEquals("Zeta", fechar(semPreco, valido).getMercadoVencedor());
    }

    @Test
    public void menorTotalVenceMesmoComNomeMaior() {
        MercadoFake barato = new MercadoFake("Zeta").preco("LEI-0001", "4.99");
        MercadoFake caro = new MercadoFake("Alfa").preco("LEI-0001", "5.00");

        assertEquals("Zeta", fechar(caro, barato).getMercadoVencedor());
    }

    private ResultadoRodada fechar(MercadoFake... mercados) {
        SistemaCompras sistema = new SistemaCompras(List.of(mercados), new RepositorioMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        return sistema.fecharRodada();
    }
}
