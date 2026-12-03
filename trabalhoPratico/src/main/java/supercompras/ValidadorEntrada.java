package supercompras;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Barricada de entrada do sistema (RN-01 e RN-02).
 *
 * Tudo o que vem do chamador passa por aqui antes de entrar no sistema. Daqui
 * para dentro, o SistemaCompras pode confiar que o identificador e a lista sao
 * validos e que a lista nao muda mais.
 *
 * Toda rejeicao lanca EntradaInvalidaException e registra um WARNING de uma
 * linha. Os textos de log e de excecao sao sempre fixos: nunca contem a
 * entrada do usuario.
 */
final class ValidadorEntrada {

    private static final Logger LOGGER = Logger.getLogger(ValidadorEntrada.class.getName());

    private static final Pattern FORMATO_COMPRADOR = Pattern.compile("[a-z0-9][a-z0-9_.-]{2,29}");
    private static final Pattern FORMATO_SKU = Pattern.compile("[A-Z]{3}-[0-9]{4}");
    private static final int MIN_ITENS = 1;
    private static final int MAX_ITENS = 20;
    private static final int MIN_QUANTIDADE = 1;
    private static final int MAX_QUANTIDADE = 999;

    private ValidadorEntrada() {
        // so metodos estaticos
    }

    // RN-01: o id deve casar inteiro com o formato.
    static void validarComprador(String compradorId) {
        if (compradorId == null || !FORMATO_COMPRADOR.matcher(compradorId).matches()) {
            throw rejeitar("identificador de comprador fora do formato",
                    "identificador de comprador invalido");
        }
    }

    /**
     * RN-02: copia a lista uma unica vez, valida a copia e devolve essa mesma
     * copia, imutavel. O mapa recebido nao e lido de novo.
     */
    static Map<String, Integer> validarLista(Map<String, Integer> itens) {
        Map<String, Integer> copia = itens == null ? null : copiar(itens);
        validarConteudo(copia);
        return Collections.unmodifiableMap(copia);
    }

    // Le o mapa recebido uma unica vez. Dai em diante so a copia e usada:
    // o que e validado e exatamente o que e guardado. Para de ler assim que
    // passa do maximo de itens: um mapa hostil nao prende o sistema num laco.
    private static Map<String, Integer> copiar(Map<String, Integer> itens) {
        Map<String, Integer> copia = new LinkedHashMap<>();
        int lidos = 0;
        try {
            for (Map.Entry<String, Integer> item : itens.entrySet()) {
                if (++lidos > MAX_ITENS) {
                    break;
                }
                copia.put(item.getKey(), item.getValue());
            }
        } catch (RuntimeException e) {
            throw rejeitar("lista ilegivel ou alterada durante a leitura", "lista de compras invalida");
        }
        if (lidos > MAX_ITENS) {
            throw rejeitar("tamanho da lista fora do permitido", "lista de compras com tamanho invalido");
        }
        return copia;
    }

    // RN-02: de 1 a 20 itens; cada SKU casa inteiro com o formato; cada quantidade de 1 a 999.
    private static void validarConteudo(Map<String, Integer> itens) {
        if (itens == null || itens.size() < MIN_ITENS || itens.size() > MAX_ITENS) {
            throw rejeitar("tamanho da lista fora do permitido",
                    "lista de compras com tamanho invalido");
        }
        for (Map.Entry<String, Integer> item : itens.entrySet()) {
            validarSku(item.getKey());
            validarQuantidade(item.getValue());
        }
    }

    private static void validarSku(String sku) {
        if (sku == null || !FORMATO_SKU.matcher(sku).matches()) {
            throw rejeitar("SKU fora do formato", "SKU invalido na lista de compras");
        }
    }

    private static void validarQuantidade(Integer quantidade) {
        if (quantidade == null || quantidade < MIN_QUANTIDADE || quantidade > MAX_QUANTIDADE) {
            throw rejeitar("quantidade fora do permitido", "quantidade invalida na lista de compras");
        }
    }

    /**
     * Ponto unico de rejeicao de entrada: registra um WARNING de uma linha e
     * devolve a excecao para o chamador lancar. Os textos sao sempre fixos:
     * nunca recebem a entrada do usuario, entao nao ha como vazar o valor nem
     * quebrar a linha do log.
     */
    static EntradaInvalidaException rejeitar(String motivoLog, String mensagem) {
        LOGGER.warning("lista rejeitada: " + motivoLog);
        return new EntradaInvalidaException(mensagem);
    }
}
