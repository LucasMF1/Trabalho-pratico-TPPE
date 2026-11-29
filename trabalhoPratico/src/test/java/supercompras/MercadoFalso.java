package supercompras;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Dublê de teste de Mercado.
 * Permite controlar nome, preços, frete e protocolo
 * sem depender de um serviço externo.
 */

final class MercadoFalso implements Mercado {

    private final String nome;
    private final Map<String, BigDecimal> precosUnitarios;
    private final BigDecimal valorFrete;
    private final String protocolo;

    private int cotacoesSolicitadas;
    private int fretesConsultados;
    private int comprasSolicitadas;

    MercadoFalso(
            String nome,
            Map<String, BigDecimal> precosUnitarios,
            BigDecimal valorFrete) {
        this(nome, precosUnitarios, valorFrete,
                "PROTOCOLO-" + nome);
    }

    MercadoFalso(
            String nome,
            Map<String, BigDecimal> precosUnitarios,
            BigDecimal valorFrete,
            String protocolo) {
        this.nome = nome;
        this.precosUnitarios = new HashMap<>(precosUnitarios);
        this.valorFrete = valorFrete;
        this.protocolo = protocolo;
    }

    @Override
    public String nome() {
        return nome;
    }

    @Override
    public Map<String, BigDecimal> cotarPrecosUnitarios(
            Map<String, Integer> itens) {
        cotacoesSolicitadas++;
        return new HashMap<>(precosUnitarios);
    }

    @Override
    public BigDecimal frete(Map<String, Integer> itens) {
        fretesConsultados++;
        return valorFrete;
    }

    @Override
    public String comprar(
            Map<String, Integer> itens,
            Map<String, BigDecimal> precosUnitarios) {
        comprasSolicitadas++;
        return protocolo;
    }

    int getCotacoesSolicitadas() {
        return cotacoesSolicitadas;
    }

    int getFretesConsultados() {
        return fretesConsultados;
    }

    int getComprasSolicitadas() {
        return comprasSolicitadas;
    }
}

