package supercompras;

import java.math.BigDecimal;
import java.util.Map;

/** Cotação válida de um mercado para o lote. */
record Cotacao(String nome, Map<String, BigDecimal> precos, BigDecimal frete, BigDecimal total)
        implements Comparable<Cotacao> {

    /**
     * RN-05: soma, por SKU, de arredondar(preço × quantidade do lote), mais arredondar(frete).
     * O arredondamento é linha a linha, não sobre a soma.
     */
    static BigDecimal calcularTotal(Map<String, Integer> lote, Map<String, BigDecimal> precos, BigDecimal frete) {
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<String, Integer> linha : lote.entrySet()) {
            BigDecimal valorDaLinha = precos.get(linha.getKey()).multiply(BigDecimal.valueOf(linha.getValue()));
            total = total.add(Dinheiro.arredondar(valorDaLinha));
        }
        return total.add(Dinheiro.arredondar(frete));
    }

    /** Ordem natural: menor total vence (RN-05); empate resolvido pelo menor nome (RN-06). */
    @Override
    public int compareTo(Cotacao outra) {
        int porTotal = total.compareTo(outra.total);
        return porTotal != 0 ? porTotal : nome.compareTo(outra.nome);
    }
}
