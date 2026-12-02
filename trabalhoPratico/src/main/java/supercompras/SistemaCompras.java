package supercompras;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Compras coletivas de supermercado.
 * (código legado: funciona "na maioria dos casos")
 */
public class SistemaCompras {
    private static final Logger LOGGER = Logger.getLogger(SistemaCompras.class.getName());
    private static final BigDecimal PRECO_MINIMO = new BigDecimal("0.01");
    private static final Pattern FORMATO_COMPRADOR = Pattern.compile("[a-z0-9][a-z0-9_.-]{2,29}");
    private static final Pattern FORMATO_SKU = Pattern.compile("[A-Z]{3}-[0-9]{4}");
    private static final int MIN_ITENS = 1;
    private static final int MAX_ITENS = 20;
    private static final int MIN_QUANTIDADE = 1;
    private static final int MAX_QUANTIDADE = 999;

    public List<Mercado> mercados;
    public PedidoRepositorio repo;
    public Map<String, Map<String, Integer>> listas = new LinkedHashMap<>();
    static int contador = 0;

    public SistemaCompras(List<Mercado> mercados, PedidoRepositorio repo) {
        this.mercados = mercados;
        this.repo = repo;
    }

    // recebe a lista de um comprador
    public void receberLista(String compradorId, Map<String, Integer> itens) {
        validarComprador(compradorId);
        Map<String, Integer> copia = itens == null ? null : copiar(itens);
        validarLista(copia);
        if (listas.containsKey(compradorId)) {
            throw rejeitar("comprador ja enviou uma lista nesta rodada",
                    "comprador ja enviou uma lista nesta rodada");
        }
        listas.put(compradorId, Collections.unmodifiableMap(copia));
    }

    // Le o mapa recebido uma unica vez. Dai em diante so a copia e usada:
    // o que e validado e exatamente o que e guardado. Para de ler assim que
    // passa do maximo de itens: um mapa hostil nao prende o sistema num laco.
    private Map<String, Integer> copiar(Map<String, Integer> itens) {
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

    // RN-01: o id deve casar inteiro com o formato.
    private void validarComprador(String compradorId) {
        if (compradorId == null || !FORMATO_COMPRADOR.matcher(compradorId).matches()) {
            throw rejeitar("identificador de comprador fora do formato",
                    "identificador de comprador invalido");
        }
    }

    // RN-02: de 1 a 20 itens; cada SKU casa inteiro com o formato; cada quantidade de 1 a 999.
    private void validarLista(Map<String, Integer> itens) {
        if (itens == null || itens.size() < MIN_ITENS || itens.size() > MAX_ITENS) {
            throw rejeitar("tamanho da lista fora do permitido",
                    "lista de compras com tamanho invalido");
        }
        for (Map.Entry<String, Integer> item : itens.entrySet()) {
            validarSku(item.getKey());
            validarQuantidade(item.getValue());
        }
    }

    private void validarSku(String sku) {
        if (sku == null || !FORMATO_SKU.matcher(sku).matches()) {
            throw rejeitar("SKU fora do formato", "SKU invalido na lista de compras");
        }
    }

    private void validarQuantidade(Integer quantidade) {
        if (quantidade == null || quantidade < MIN_QUANTIDADE || quantidade > MAX_QUANTIDADE) {
            throw rejeitar("quantidade fora do permitido", "quantidade invalida na lista de compras");
        }
    }

    /**
     * Ponto unico de rejeicao de entrada (RN-01/RN-02): registra um WARNING de uma
     * linha e devolve a excecao para o chamador lancar. Os textos sao sempre fixos:
     * nunca recebem a entrada do usuario, entao nao ha como vazar o valor nem
     * quebrar a linha do log.
     */
    private static EntradaInvalidaException rejeitar(String motivoLog, String mensagem) {
        LOGGER.warning("lista rejeitada: " + motivoLog);
        return new EntradaInvalidaException(mensagem);
    }

    // fecha a rodada: cota, compra e divide
    public ResultadoRodada fecharRodada() {
        contador++;
        Map<String, Integer> lote = montarLote();
        // pede cotacao pra todo mundo
        Mercado vencedor = null;
        String nomeVencedor = null;
        double melhorTotal = 999999999;
        Map<String, BigDecimal> melhorPrecos = null;
        BigDecimal freteLote = null;
        for (Mercado m : mercados) {
            Cotacao cotacao = cotarMercado(m, lote);
            if (cotacao != null && cotacao.totalItens() < melhorTotal) {
                melhorTotal = cotacao.totalItens();
                vencedor = m;
                nomeVencedor = cotacao.nome();
                melhorPrecos = cotacao.precos();
                freteLote = cotacao.frete();
            }
        }
        // compra
        String protocolo = null;
        try {
            protocolo = vencedor.comprar(lote, melhorPrecos);
        } catch (Exception e) {
            e.printStackTrace();
        }
        ResultadoRodada r = new ResultadoRodada();
        r.mercadoVencedor = nomeVencedor;
        r.protocolo = protocolo;
        BigDecimal totalLote = BigDecimal.ZERO;
        BigDecimal divisorFrete = BigDecimal.valueOf(listas.size());
        // divide entre os compradores, em ordem crescente de comprador (RN-09)
        List<String> compradores = new ArrayList<>(listas.keySet());
        Collections.sort(compradores);
        for (String c : compradores) {
            Map<String, Integer> l = listas.get(c);
            Pedido p = new Pedido();
            p.setId(protocolo + "-" + c);
            p.setCompradorId(c);
            p.setMercado(nomeVencedor);
            p.setProtocolo(protocolo);
            p.setItens(l);
            BigDecimal sub = BigDecimal.ZERO;
            Map<String, BigDecimal> valores = new HashMap<>();
            for (String sku : l.keySet()) {
                BigDecimal v = Moeda.escala(melhorPrecos.get(sku).multiply(BigDecimal.valueOf(l.get(sku))));
                valores.put(sku, v);
                sub = sub.add(v);
            }
            sub = Moeda.escala(sub);
            p.setValoresPorSku(valores);
            p.setSubtotal(sub);
            BigDecimal f = freteLote.divide(divisorFrete, Moeda.ESCALA, RoundingMode.HALF_EVEN);
            p.setFrete(f);
            BigDecimal tot = Moeda.escala(sub.add(f));
            p.setTotal(tot);
            totalLote = totalLote.add(tot);
            r.pedidos.add(p);
            repo.salvar(p);
        }
        r.totalLote = Moeda.escala(totalLote);
        listas.clear();
        return r;
    }

    private Map<String, Integer> montarLote() {
        Map<String, Integer> quantidadesPorSku = new TreeMap<>();
        for (String c : listas.keySet()) {
            Map<String, Integer> l = listas.get(c);
            for (String sku : l.keySet()) {
                if (quantidadesPorSku.containsKey(sku)) {
                    quantidadesPorSku.put(sku, quantidadesPorSku.get(sku) + l.get(sku));
                } else {
                    quantidadesPorSku.put(sku, l.get(sku));
                }
            }
        }
        return Map.copyOf(quantidadesPorSku);
    }

    private Cotacao cotarMercado(Mercado mercado, Map<String, Integer> lote) {
        try {
            String nome = mercado.nome();
            if (nome == null || nome.isBlank()) {
                LOGGER.warning("Cotação desqualificada por nome de mercado inválido.");
                return null;
            }
            Map<String, BigDecimal> precosRecebidos = mercado.cotarPrecosUnitarios(lote);
            if (precosRecebidos == null) {
                LOGGER.warning("Cotação desqualificada por mapa de preços nulo.");
                return null;
            }
            Map<String, BigDecimal> precos = new HashMap<>();
            double totalItens = 0;
            for (String sku : lote.keySet()) {
                BigDecimal preco = precosRecebidos.get(sku);
                if (preco == null || preco.compareTo(PRECO_MINIMO) < 0) {
                    LOGGER.warning("Cotação desqualificada por item do lote sem preço válido.");
                    return null;
                }
                precos.put(sku, preco);
                totalItens += preco.doubleValue() * lote.get(sku);
            }
            BigDecimal frete = mercado.frete(lote);
            if (frete == null || frete.signum() < 0) {
                LOGGER.warning("Cotação desqualificada por frete inválido.");
                return null;
            }
            return new Cotacao(nome, Map.copyOf(precos), frete, totalItens);
        } catch (MercadoIndisponivelException | RuntimeException e) {
            LOGGER.warning("Cotação desqualificada por falha na consulta ao mercado.");
            return null;
        }
    }

    private record Cotacao(String nome, Map<String, BigDecimal> precos, BigDecimal frete, double totalItens) {}
}
