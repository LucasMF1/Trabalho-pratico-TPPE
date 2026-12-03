# Code smells do sistema legado

Registro da Frente A, feito a partir da leitura do codigo em `772e660` e dos testes de caracterizacao em `CaracterizacaoLegadoTest`.

| # | Smell | Onde |
|---|---|---|
| 1 | `double` para dinheiro | `SistemaCompras.fecharRodada` com `Math.round` |
| 2 | Metodo longo | `SistemaCompras.fecharRodada()` monta o lote, cota precos, escolhe o mercado, realiza a compra, divide o lote e persiste os pedidos |
| 3 | Campos publicos / estado exposto | `SistemaCompras`, `ResultadoRodada` e `Pedido` |
| 4 | Estado estatico | `static int contador` em `SistemaCompras` |
| 5 | Numeros e textos magicos | `999999999` e `System.out.println` |
| 6 | Comentario que mente | "frete a gente soma depois", mas o frete só é consultado após a compra e fica fora da comparação entre mercados |
| 7 | `null` como sinal | `receberLista` retorna quando a lista é nula. Na cotação, `precos.get(sku)` retorna `null` para um SKU ausente e `fecharRodada()` soma zero para esse item. |
| 8 | Exposicao de estrutura interna | `Pedido.setItens()` e `Pedido.getItens()` guardam e devolvem a mesma referencia. `SistemaCompras.fecharRodada()` passa o proprio mapa mutavel `lote` a `Mercado.cotarPrecosUnitarios(lote)`. O mercado pode alterar o mapa que o sistema ainda usa para calcular o total e realizar a compra. |
| 9 | Injecao de SQL | `PedidoRepositorioJdbc` concatena valores na query |
| 10 | Captura larga e erro engolido | A cotação usa `catch (Throwable)`, que também captura `Error`. Na compra, a exceção só gera `e.printStackTrace()`. Na consulta de frete, o `catch (Exception)` está vazio. |
| 11 | Obsessao por primitivos | `compradorId` e SKU como `String` sem validacao |
| 12 | Codigo duplicado | arredondamento `Math.round(x*100)/100.0` repetido |
| 13 | Recurso JDBC nao fechado | `Statement` e `ResultSet` ficam abertos |

Defeitos de comportamento confirmados pela caracterizacao: aceita comprador fora do formato, ignora lista nula em silencio, divide o frete igualmente, escolhe o mercado ignorando o frete e nao faz fail-over (deixa o protocolo nulo).

## RN-04 · Rastreamento da cotação no legado

Com 5 unidades de `LEI-0001` e 1 de `ARR-0002`, `fecharRodada()` chama `cotarPrecosUnitarios(lote)` para cada mercado e percorre os SKUs do lote.

| Mercado | Preço de `LEI-0001` | Preço de `ARR-0002` | Total comparado |
|---|---:|---:|---:|
| Completo | R$ 1,00 | R$ 2,00 | R$ 7,00 |
| Incompleto | R$ 1,00 | Ausente | R$ 5,00 |

O SKU ausente soma zero, então o mercado incompleto vence e recebe `comprar(lote, melhorPrecos)` com o lote inteiro. Só depois da tentativa de compra o sistema consulta `frete(lote)`, apenas no vencedor. Se a compra retornar normalmente, o cálculo do pedido que contém `ARR-0002` chama `doubleValue()` sobre o preço ausente e lança `NullPointerException`.

A RN-04 exige desqualificar a cotação com SKU ausente antes de escolher quem recebe a compra.

## RN-05 e RN-06 · Diagnóstico antes da implementação

| Regra | Onde | Comportamento legado | Evidência RED |
|---|---|---|---|
| RN-05 · Frete fora da comparação | `SistemaCompras.cotarMercado()` e `SistemaCompras.fecharRodada()` | `Cotacao.totalItens` acumula somente `preço × quantidade`; o frete é consultado, mas não participa da seleção do vencedor. | `RN05TotalMercadoTest.consideraFreteNaEscolhaDoMercado` |
| RN-05 · Sem arredondamento por linha | `SistemaCompras.cotarMercado()` | A soma é acumulada em `double`, sem arredondar cada SKU para duas casas com `HALF_EVEN`. | `RN05TotalMercadoTest.arredondaCadaLinhaAntesDeSomar` |
| RN-05 · Política de arredondamento ausente | `SistemaCompras.cotarMercado()` | O total usado na comparação não aplica `BigDecimal.setScale(2, RoundingMode.HALF_EVEN)`. | `RN05TotalMercadoTest.aplicaHalfEvenAntesDeResolverEmpate` |
| RN-06 · Desempate dependente da entrada | `SistemaCompras.fecharRodada()` na condição `cotacao.totalItens() < melhorTotal` | Em igualdade, o primeiro mercado informado permanece vencedor; não há comparação por `nome()` com `String.compareTo`. | `RN06DesempateTest` |

Os testes acima foram adaptados à estrutura atual do repositório: reutilizam `MercadoFake` e `RepositorioMemoria`, mantêm o pacote `supercompras` e usam preços válidos conforme a RN-04 (mínimo de R$ 0,01). Na etapa RED, eles falhavam na implementação legada por motivos de negócio, não por erro de compilação. Após a etapa GREEN, todos passam (seção abaixo).

## RN-05 e RN-06 · Resolução (GREEN)

| Regra | Correção | Onde | Teste que protege |
|---|---|---|---|
| RN-05 · Frete fora da comparação | O total da cotação passa a incluir `arredondar(frete)`. | `SistemaCompras.cotarMercado()` | `RN05TotalMercadoTest.consideraFreteNaEscolhaDoMercado` |
| RN-05 · Sem arredondamento por linha | Cada linha é `arredondar(preço × quantidade do lote)` e o total é a soma das linhas arredondadas, em `BigDecimal`. | `SistemaCompras.cotarMercado()` | `RN05TotalMercadoTest.arredondaCadaLinhaAntesDeSomar` |
| RN-05 · Política de arredondamento ausente | Novo método `arredondar`, com `setScale(2, RoundingMode.HALF_EVEN)` e constantes `ESCALA_MONETARIA` e `MODO_ARREDONDAMENTO`. | `SistemaCompras.arredondar()` | `RN05TotalMercadoTest.aplicaHalfEvenAntesDeResolverEmpate` |
| RN-06 · Desempate dependente da entrada | `Cotacao` implementa `Comparable<Cotacao>`: menor total vence e, em empate, menor `nome()` via `String.compareTo`. A escolha usa `compareTo` no lugar de `<` estrito. | `SistemaCompras.fecharRodada()` e `SistemaCompras.Cotacao` | `RN06DesempateTest` |

O teste de caracterização `CaracterizacaoRodadaTest.escolhaDeMercadoIgnoraOFrete` registrava o defeito corrigido e contradizia a RN-05. Por isso foi removido na mesma mudança. Os defeitos de comportamento da seção inicial que ainda valem são os das regras pendentes (RN-01, RN-02, RN-07 e RN-08, entre outras); "escolhe o mercado ignorando o frete" deixou de valer.

### Efeito sobre os smells da tabela inicial

| # | Smell | Situação |
|---|---|---|
| 1 | `double` para dinheiro | Parcial. A cotação e a comparação entre mercados usam `BigDecimal`. O fracionamento e os totais em `fecharRodada()` ainda usam `double` (RN-07 e RN-09). |
| 5 | Números e textos mágicos | Parcial. `999999999` foi removido. O `System.out.println` em `receberLista` permanece (RN-02). |
| 6 | Comentário que mente | Resolvido. O comentário sobre o frete não existe mais e o frete participa da comparação. |
| 12 | Código duplicado | Parcial. A política de arredondamento está centralizada em `Dinheiro.arredondar` e usada por `Cotacao.calcularTotal` (ver seção de refatoração abaixo). `Math.round(x * 100) / 100.0` ainda se repete em `fecharRodada()` (RN-07 e RN-09). |

### Testes de borda adicionais

`RN05RN06BordasTest` cobre arredondamento `HALF_EVEN` do frete, desempate com três mercados em qualquer ordem, comparação sensível a maiúsculas, mercado desqualificado fora do desempate e menor total vencendo mesmo com nome maior.

## RN-05 e RN-06 · Refatoração (REFACTOR)

Feita após o GREEN, em passos pequenos, com a suíte verde (37 testes) ao final de cada passo e sem alterar nenhum teste.

| # | Refatoração | Onde | Motivo | Testes que protegem |
|---|---|---|---|---|
| 1 | Extract Class (com Move Method e Move Field) | Novo `Dinheiro`: `arredondar`, `ESCALA` e `MODO_ARREDONDAMENTO` saem de `SistemaCompras` | A política de arredondamento era responsabilidade misturada em `SistemaCompras`. Fica num ponto único, reutilizável por RN-07 e RN-09 (smell 12). | `RN05TotalMercadoTest.aplicaHalfEvenAntesDeResolverEmpate`, `RN05RN06BordasTest.arredondaOFreteEmHalfEvenAntesDeSomar` |
| 2 | Move Class | `Cotacao` deixa de ser record privado de `SistemaCompras` e vira arquivo próprio, com o `compareTo` (RN-06) | Reduz o tamanho de `SistemaCompras` e deixa a ordenação visível. | `RN06DesempateTest`, `RN05RN06BordasTest.desempateComTresMercadosIndependeDaOrdem` |
| 3 | Extract Method | `Cotacao.calcularTotal(lote, precos, frete)`, chamado por `SistemaCompras.cotarMercado()` | A fórmula da RN-05 fica em um só lugar e `cotarMercado()` passa a só validar a cotação. | `RN05TotalMercadoTest.arredondaCadaLinhaAntesDeSomar`, `RN05RN06BordasTest.arredondaCadaLinhaEmVezDeArredondarASoma` |

Decisões de escopo:

- `cotarMercado()` permanece em `SistemaCompras`: `CotacaoTest` observa o log pelo logger dessa classe, e mover o método exigiria alterar o teste, o que um `refactor` não pode fazer.
- A troca das variáveis temporárias de `fecharRodada()` (`vencedor`, `nomeVencedor`, `melhorPrecos`, `freteLote`) por uma única `Cotacao` com o `Mercado` ficou para a RN-08. O legado, sem nenhum mercado válido, falha de modo específico nesse trecho, e alterá-lo agora mudaria o comportamento.

Lacuna de teste encontrada durante o REFACTOR: ao sabotar a implementação para arredondar só a soma, em vez de cada linha, a suíte continuava verde. O teste `arredondaCadaLinhaAntesDeSomar` só detectava a ausência total de arredondamento, porque na versão sabotada os totais empatavam e o desempate por nome coincidia com o resultado esperado. Foi acrescentado `RN05RN06BordasTest.arredondaCadaLinhaEmVezDeArredondarASoma`, que falha com essa sabotagem. Também foram confirmadas as sabotagens de `HALF_UP` no lugar de `HALF_EVEN`, de frete sem arredondar e de desempate removido: todas derrubam testes.
