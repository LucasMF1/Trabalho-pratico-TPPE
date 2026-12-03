package supercompras;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Política de arredondamento monetário do sistema (RN-05, RN-09). */
final class Dinheiro {
    static final int ESCALA = 2;
    static final RoundingMode MODO_ARREDONDAMENTO = RoundingMode.HALF_EVEN;

    private Dinheiro() {}

    /** x com 2 casas decimais, HALF_EVEN. */
    static BigDecimal arredondar(BigDecimal valor) {
        return valor.setScale(ESCALA, MODO_ARREDONDAMENTO);
    }
}
