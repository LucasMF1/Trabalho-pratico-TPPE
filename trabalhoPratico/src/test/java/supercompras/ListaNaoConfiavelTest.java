package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Collections;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

/**
 * RN-02: o mapa recebido nao e confiavel. O chamador pode altera-lo depois
 * (inclusive em outra thread) ou ele pode ter uma implementacao maliciosa.
 * O que foi validado e exatamente o que foi guardado.
 */
public class ListaNaoConfiavelTest {

    private SistemaCompras novoSistema() {
        MercadoFake m = new MercadoFake("mercado")
                .preco("LEI-0001", "1.00")
                .preco("ARR-0002", "2.00");
        return new SistemaCompras(List.of(m), new RepositorioMemoria());
    }

    private static Map<String, Integer> itensDoPedido(SistemaCompras s, String compradorId) {
        for (Pedido p : s.fecharRodada().getPedidos()) {
            if (p.getCompradorId().equals(compradorId)) {
                return p.getItens();
            }
        }
        throw new AssertionError("sem pedido para " + compradorId);
    }

    // ---------- dubles de mapas hostis ----------

    /** Mostra um conteudo na primeira leitura e outro em todas as seguintes. */
    private static class MapaQueMudaDepoisDaPrimeiraLeitura extends AbstractMap<String, Integer> {
        private final Map<String, Integer> primeira;
        private final Map<String, Integer> depois;
        private int leituras;

        MapaQueMudaDepoisDaPrimeiraLeitura(Map<String, Integer> primeira, Map<String, Integer> depois) {
            this.primeira = primeira;
            this.depois = depois;
        }

        @Override
        public Set<Entry<String, Integer>> entrySet() {
            leituras++;
            return (leituras == 1 ? primeira : depois).entrySet();
        }

        @Override
        public int size() {
            return primeira.size();
        }
    }

    /** Item cujo valor muda a cada chamada de getValue(). */
    private static class ItemQueMuda implements Map.Entry<String, Integer> {
        private final String sku;
        private final Integer[] valores;
        private int chamadas;

        ItemQueMuda(String sku, Integer... valores) {
            this.sku = sku;
            this.valores = valores;
        }

        @Override public String getKey() { return sku; }

        @Override
        public Integer getValue() {
            Integer v = valores[Math.min(chamadas, valores.length - 1)];
            chamadas++;
            return v;
        }

        @Override public Integer setValue(Integer value) { throw new UnsupportedOperationException(); }
    }

    private static class MapaComUmItem extends AbstractMap<String, Integer> {
        private final Entry<String, Integer> item;

        MapaComUmItem(Entry<String, Integer> item) {
            this.item = item;
        }

        @Override
        public Set<Entry<String, Integer>> entrySet() {
            return Collections.singleton(item);
        }

        @Override
        public int size() {
            return 1;
        }
    }

    /** Diz ter 1 item, mas entrega 21. */
    private static class MapaQueMenteOTamanho extends AbstractMap<String, Integer> {
        private final Map<String, Integer> real = new LinkedHashMap<>();

        MapaQueMenteOTamanho() {
            for (int i = 1; i <= 21; i++) {
                real.put(String.format("LEI-%04d", i), 1);
            }
        }

        @Override public Set<Entry<String, Integer>> entrySet() { return real.entrySet(); }
        @Override public int size() { return 1; }
    }

    /** Falha ao ser lido, com a excecao escolhida. */
    private static class MapaQueFalha extends AbstractMap<String, Integer> {
        private final RuntimeException runtime;
        private final Error erro;

        MapaQueFalha(RuntimeException runtime) { this.runtime = runtime; this.erro = null; }
        MapaQueFalha(Error erro) { this.runtime = null; this.erro = erro; }

        @Override
        public Set<Entry<String, Integer>> entrySet() {
            if (erro != null) {
                throw erro;
            }
            throw runtime;
        }

        @Override public int size() { return 1; }
    }

    /** Simula outra thread alterando o mapa no meio da leitura. */
    private static class MapaAlteradoDuranteALeitura extends AbstractMap<String, Integer> {
        @Override
        public Set<Entry<String, Integer>> entrySet() {
            return new AbstractSet<>() {
                @Override
                public Iterator<Entry<String, Integer>> iterator() {
                    return new Iterator<>() {
                        private boolean entregouPrimeiro;

                        @Override public boolean hasNext() { return true; }

                        @Override
                        public Entry<String, Integer> next() {
                            if (!entregouPrimeiro) {
                                entregouPrimeiro = true;
                                return new SimpleEntry<>("LEI-0001", 1);
                            }
                            throw new ConcurrentModificationException();
                        }
                    };
                }

                @Override public int size() { return 2; }
            };
        }

        @Override public int size() { return 2; }
    }

    /**
     * Iterador que nunca termina: repete ciclicamente os SKUs dados. A memoria
     * fica limitada (poucas chaves distintas) e, se o teste estourar o tempo,
     * a interrupcao da thread encerra o laco.
     */
    private static class MapaQueNuncaTermina extends AbstractMap<String, Integer> {
        private final String[] skus;

        MapaQueNuncaTermina(String... skus) {
            this.skus = skus;
        }

        @Override
        public Set<Entry<String, Integer>> entrySet() {
            return new AbstractSet<>() {
                @Override
                public Iterator<Entry<String, Integer>> iterator() {
                    return new Iterator<>() {
                        private long i;

                        @Override public boolean hasNext() { return true; }

                        @Override
                        public Entry<String, Integer> next() {
                            if (Thread.currentThread().isInterrupted()) {
                                throw new IllegalStateException("teste encerrado por tempo");
                            }
                            return new SimpleEntry<>(skus[(int) (i++ % skus.length)], 1);
                        }
                    };
                }

                @Override public int size() { return 1; }
            };
        }

        @Override public int size() { return 1; }
    }

    private static String[] skusDistintos(int n) {
        String[] skus = new String[n];
        for (int i = 0; i < n; i++) {
            skus[i] = String.format("LEI-%04d", i + 1);
        }
        return skus;
    }

    // ---------- chamador altera a lista depois de enviar ----------

    @Test
    public void alterarAListaDepoisDeEnviarNaoMudaOPedido() {
        SistemaCompras s = novoSistema();
        Map<String, Integer> lista = new HashMap<>();
        lista.put("LEI-0001", 2);
        s.receberLista("ana", lista);

        lista.put("LEI-0001", 0);     // valor que seria invalido
        lista.put("ARR-0002", 5000);  // item que nunca foi validado

        assertEquals(Map.of("LEI-0001", 2), itensDoPedido(s, "ana"));
    }

    @Test
    public void esvaziarAListaDepoisDeEnviarNaoMudaOPedido() {
        SistemaCompras s = novoSistema();
        Map<String, Integer> lista = new HashMap<>();
        lista.put("LEI-0001", 2);
        s.receberLista("ana", lista);

        lista.clear();

        assertEquals(Map.of("LEI-0001", 2), itensDoPedido(s, "ana"));
    }

    // ---------- mapa malicioso ----------

    @Test
    public void mapaQueMudaDepoisDaValidacaoNaoMudaOPedido() {
        SistemaCompras s = novoSistema();
        s.receberLista("ana", new MapaQueMudaDepoisDaPrimeiraLeitura(
                Map.of("LEI-0001", 1),
                Map.of("LEI-0001", 500)));

        assertEquals(Map.of("LEI-0001", 1), itensDoPedido(s, "ana"));
    }

    @Test
    public void itemCujoValorMudaGuardaOValorValidado() {
        SistemaCompras s = novoSistema();
        s.receberLista("ana", new MapaComUmItem(new ItemQueMuda("LEI-0001", 1, 5000)));

        assertEquals(Map.of("LEI-0001", 1), itensDoPedido(s, "ana"));
    }

    @Test(expected = EntradaInvalidaException.class)
    public void mapaQueMenteOTamanhoERejeitado() {
        novoSistema().receberLista("ana", new MapaQueMenteOTamanho());
    }

    @Test(expected = EntradaInvalidaException.class)
    public void mapaQueLancaExcecaoAoSerLidoERejeitado() {
        novoSistema().receberLista("ana", new MapaQueFalha(new IllegalStateException("hostil")));
    }

    @Test(expected = EntradaInvalidaException.class)
    public void mapaAlteradoPorOutraThreadDuranteALeituraERejeitado() {
        novoSistema().receberLista("ana", new MapaAlteradoDuranteALeitura());
    }

    @Test(timeout = 2000, expected = EntradaInvalidaException.class)
    public void mapaQueNuncaTerminaDeIterarERejeitado() {
        novoSistema().receberLista("ana", new MapaQueNuncaTermina(skusDistintos(21)));
    }

    @Test(timeout = 2000, expected = EntradaInvalidaException.class)
    public void mapaQueRepeteAMesmaChaveParaSempreERejeitado() {
        novoSistema().receberLista("ana", new MapaQueNuncaTermina("LEI-0001"));
    }

    @Test(expected = StackOverflowError.class)
    public void errorDaJvmNaoECapturado() {
        novoSistema().receberLista("ana", new MapaQueFalha(new StackOverflowError()));
    }

    @Test
    public void mapaHostilRejeitadoNaoDeixaRastro() {
        SistemaCompras s = novoSistema();
        try {
            s.receberLista("ana", new MapaQueFalha(new IllegalStateException("hostil")));
            fail("deveria rejeitar a lista");
        } catch (EntradaInvalidaException esperado) {
            // ok
        }

        s.receberLista("ana", Map.of("LEI-0001", 3)); // o id continua livre

        assertEquals(Map.of("LEI-0001", 3), itensDoPedido(s, "ana"));
    }
}
