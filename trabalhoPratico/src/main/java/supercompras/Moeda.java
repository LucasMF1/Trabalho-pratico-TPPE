package supercompras;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Valores monetarios: BigDecimal com escala 2 e arredondamento HALF_EVEN (RN-09).
 * Centraliza o arredondamento que antes estava espalhado em Math.round.
 */
final class Moeda {

    static final int ESCALA = 2;

    private Moeda() {
    }

    static BigDecimal escala(BigDecimal valor) {
        return valor.setScale(ESCALA, RoundingMode.HALF_EVEN);
    }

    static long paraCentavos(BigDecimal valor) {
        return valor.movePointRight(ESCALA).longValueExact();
    }

    static BigDecimal deCentavos(long centavos) {
        return BigDecimal.valueOf(centavos, ESCALA);
    }
}
