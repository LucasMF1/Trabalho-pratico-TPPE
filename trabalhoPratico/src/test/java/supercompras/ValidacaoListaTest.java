package supercompras;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * RN-02: a lista e um mapa SKU -> quantidade.
 * SKU casa inteiro com [A-Z]{3}-[0-9]{4} (so ASCII); quantidade de 1 a 999;
 * de 1 a 20 itens; mapa nulo, chave nula ou valor nulo sao invalidos.
 * Entrada invalida lanca EntradaInvalidaException.
 */
public class ValidacaoListaTest {

    private SistemaCompras novoSistema() {
        MercadoFake m = new MercadoFake("mercado").preco("LEI-0001", "1.00");
        return new SistemaCompras(List.of(m), new RepositorioMemoria());
    }

    private static Map<String, Integer> listaCom(String sku, Integer quantidade) {
        Map<String, Integer> lista = new HashMap<>(); // Map.of nao aceita null
        lista.put(sku, quantidade);
        return lista;
    }

    private static Map<String, Integer> listaComItens(int quantidadeDeItens) {
        Map<String, Integer> lista = new LinkedHashMap<>();
        for (int i = 1; i <= quantidadeDeItens; i++) {
            lista.put(String.format("LEI-%04d", i), 1);
        }
        return lista;
    }

    private void rejeitaSku(String sku) {
        novoSistema().receberLista("ana", listaCom(sku, 1));
    }

    private void rejeitaQuantidade(Integer quantidade) {
        novoSistema().receberLista("ana", listaCom("LEI-0001", quantidade));
    }

    // ---------- mapa e tamanho da lista ----------

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaListaNula() {
        novoSistema().receberLista("ana", null);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaListaVazia() {
        novoSistema().receberLista("ana", new HashMap<>());
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaListaCom21Itens() {
        novoSistema().receberLista("ana", listaComItens(21));
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaListaComUmItemInvalidoNoFinal() {
        Map<String, Integer> lista = listaComItens(3);
        lista.put("lei-0099", 1); // o invalido vem por ultimo: todos os itens precisam ser checados
        novoSistema().receberLista("ana", lista);
    }

    // ---------- SKU ----------

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuNulo() {
        rejeitaSku(null);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuVazio() {
        rejeitaSku("");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuMinusculo() {
        rejeitaSku("lei-0001");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuSemHifen() {
        rejeitaSku("LEI0001");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComLetrasAMenos() {
        rejeitaSku("LE-0001");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComLetrasAMais() {
        rejeitaSku("LEIT-0001");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComDigitosAMenos() {
        rejeitaSku("LEI-001");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComDigitosAMais() {
        rejeitaSku("LEI-00011");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComQuebraDeLinhaNoFinal() {
        rejeitaSku("LEI-0001\n");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComQuebraDeLinhaNoInicio() {
        rejeitaSku("\nLEI-0001");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComQuebraDeLinhaNoMeio() {
        rejeitaSku("LEI-\n0001");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComEspacoNasPontas() {
        rejeitaSku(" LEI-0001 ");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComLetraAcentuada() {
        rejeitaSku("LÉI-0001"); // LÉI-0001
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComLetraCirilicaParecidaComAscii() {
        rejeitaSku("LЕI-0001"); // 'Е' cirilico, igual a 'E' na tela
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComDigitoArabico() {
        rejeitaSku("LEI-١٢٣٤");
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaSkuComDigitoFullwidth() {
        rejeitaSku("LEI-０００１"); // LEI-０００１
    }

    // ---------- quantidade ----------

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaQuantidadeNula() {
        rejeitaQuantidade(null);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaQuantidadeZero() {
        rejeitaQuantidade(0);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaQuantidadeNegativa() {
        rejeitaQuantidade(-1);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaQuantidadeMinimaDoInteiro() {
        rejeitaQuantidade(Integer.MIN_VALUE);
    }

    @Test(expected = EntradaInvalidaException.class)
    public void rejeitaQuantidade1000() {
        rejeitaQuantidade(1000);
    }

    // ---------- limites validos ----------

    @Test
    public void aceitaQuantidadesNosLimites() {
        SistemaCompras s = novoSistema();
        s.receberLista("ana", listaCom("LEI-0001", 1));
        s.receberLista("bia", listaCom("LEI-0001", 999));
    }

    @Test
    public void aceitaSkusNosLimitesDoFormato() {
        SistemaCompras s = novoSistema();
        s.receberLista("ana", listaCom("AAA-0000", 1));
        s.receberLista("bia", listaCom("ZZZ-9999", 1));
    }

    @Test
    public void aceitaListasComUmEVinteItens() {
        SistemaCompras s = novoSistema();
        s.receberLista("ana", listaComItens(1));
        s.receberLista("bia", listaComItens(20));
    }
}
