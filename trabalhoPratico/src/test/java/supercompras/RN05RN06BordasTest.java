package supercompras;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.Test;

public class RN05RN06BordasTest {

    @Test
    public void arredondaOFreteEmHalfEvenAntesDeSomar() {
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
        MercadoFake semPreco = new MercadoFake("Alfa");
        MercadoFake valido = new MercadoFake("Zeta").preco("LEI-0001", "5.00");

        assertEquals("Zeta", fechar(semPreco, valido).getMercadoVencedor());
    }

    @Test
    public void menorTotalVenceMesmoComNomeMaior() {
        MercadoFake barato = new MercadoFake("Zeta").preco("LEI-0001", "4.99");
        MercadoFake caro = new MercadoFake("Alfa").preco("LEI-0001", "5.00");

        assertEquals("Zeta", fechar(caro, barato).getMercadoVencedor());
    }

    @Test
    public void arredondaCadaLinhaEmVezDeArredondarASoma() {
        // Z por linha: 0,01 + 0,01 = 0,02. Arredondando so a soma: 0,0298 -> 0,03.
        // A por linha: 0,01 + 0,02 = 0,03 (tambem 0,03 pela soma).
        // Correto: Z (0,02) vence. Se arredondar so a soma, empata em 0,03 e A venceria pelo nome.
        MercadoFake z = new MercadoFake("Z").preco("AAA-0001", "0.0149").preco("BBB-0002", "0.0149");
        MercadoFake a = new MercadoFake("A").preco("AAA-0001", "0.0100").preco("BBB-0002", "0.0200");
        SistemaCompras sistema = new SistemaCompras(List.of(a, z), new RepositorioMemoria());
        sistema.receberLista("ana", Map.of("AAA-0001", 1, "BBB-0002", 1));

        assertEquals("Z", sistema.fecharRodada().getMercadoVencedor());
    }

    private ResultadoRodada fechar(MercadoFake... mercados) {
        SistemaCompras sistema = new SistemaCompras(List.of(mercados), new RepositorioMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        return sistema.fecharRodada();
    }
}
