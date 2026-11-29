package supercompras;

import static org.junit.Assert.assertEquals;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** Testes de caracterização da regra RN-06: escolha do mercado com menor preço total. */
public class SistemaComprasRN06Test {

    @Test
    public void deveDesempatarPeloMenorNomeIndependentementeDaOrdemInformada() {
        MercadoFalso mercadoZeta = mercado("Zeta");
        MercadoFalso mercadoAlfa = mercado("Alfa");

        ResultadoRodada resultadoOrdemOriginal = fecharRodada(
            mercadoZeta, mercadoAlfa
        );

        ResultadoRodada resultadoOrdemInvertida = fecharRodada(
            mercadoAlfa, mercadoZeta
        );

        assertEquals(
            "Alfa",
            resultadoOrdemOriginal.getMercadoVencedor()
        );

        assertEquals(
            "Alfa",
            resultadoOrdemInvertida.getMercadoVencedor()
        );
    }

    
    @Test
    public void deveEscolherMenorNomeMesmoQuandoTresMercadosEmpatam() {
        ResultadoRodada resultado = fecharRodada(
            mercado("Zeta"),
            mercado("Beta"),
            mercado("Alfa")
        );

        assertEquals(
            "Alfa",
            resultado.getMercadoVencedor()
        );
    }

    // Métodos auxiliares para os testes

    private ResultadoRodada fecharRodada(Mercado... mercados) {
        SistemaCompras sistema = new SistemaCompras(
            List.of(mercados),
            new PedidoRepositorioMemoria()
        );

        sistema.receberLista(
            "comprador-teste",
            Map.of("ITEM-1", 1)
        );

        return sistema.fecharRodada();
    }

    private MercadoFalso mercado(String nome) {
        return new MercadoFalso(
            nome,
            Map.of("ITEM-1", new BigDecimal("10.00")),
            new BigDecimal("0.00")
        );
    }
}

