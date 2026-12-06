# Code smells do sistema legado

Registro da Frente A, feito a partir da leitura do codigo em `772e660` e dos testes de caracterizacao em `CaracterizacaoLegadoTest`.

| #   | Smell                            | Onde                                                                                                                                                                                                                                                                                          |
| --- | -------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | `double` para dinheiro           | `SistemaCompras.fecharRodada` com `Math.round`                                                                                                                                                                                                                                                |
| 2   | Metodo longo                     | `SistemaCompras.fecharRodada()` monta o lote, cota precos, escolhe o mercado, realiza a compra, divide o lote e persiste os pedidos                                                                                                                                                           |
| 3   | Campos publicos / estado exposto | `SistemaCompras`, `ResultadoRodada` e `Pedido`                                                                                                                                                                                                                                                |
| 4   | Estado estatico                  | `static int contador` em `SistemaCompras`                                                                                                                                                                                                                                                     |
| 5   | Numeros e textos magicos         | `999999999` e `System.out.println`                                                                                                                                                                                                                                                            |
| 6   | Comentario que mente             | "frete a gente soma depois", mas o frete só é consultado após a compra e fica fora da comparação entre mercados                                                                                                                                                                               |
| 7   | `null` como sinal                | `receberLista` retorna quando a lista é nula. Na cotação, `precos.get(sku)` retorna `null` para um SKU ausente e `fecharRodada()` soma zero para esse item.                                                                                                                                   |
| 8   | Exposicao de estrutura interna   | `Pedido.setItens()` e `Pedido.getItens()` guardam e devolvem a mesma referencia. `SistemaCompras.fecharRodada()` passa o proprio mapa mutavel `lote` a `Mercado.cotarPrecosUnitarios(lote)`. O mercado pode alterar o mapa que o sistema ainda usa para calcular o total e realizar a compra. |
| 9   | Injecao de SQL                   | `PedidoRepositorioJdbc` concatena valores na query                                                                                                                                                                                                                                            |
| 10  | Captura larga e erro engolido    | A cotação usa `catch (Throwable)`, que também captura `Error`. Na compra, a exceção só gera `e.printStackTrace()`. Na consulta de frete, o `catch (Exception)` está vazio.                                                                                                                    |
| 11  | Obsessao por primitivos          | `compradorId` e SKU como `String` sem validacao                                                                                                                                                                                                                                               |
| 12  | Codigo duplicado                 | arredondamento `Math.round(x*100)/100.0` repetido                                                                                                                                                                                                                                             |
| 13  | Recurso JDBC nao fechado         | `Statement` e `ResultSet` ficam abertos                                                                                                                                                                                                                                                       |

Defeitos de comportamento confirmados pela caracterizacao: aceita comprador fora do formato, ignora lista nula em silencio, divide o frete igualmente, escolhe o mercado ignorando o frete e nao faz fail-over (deixa o protocolo nulo).

## RN-04 · Rastreamento da cotação no legado

Com 5 unidades de `LEI-0001` e 1 de `ARR-0002`, `fecharRodada()` chama `cotarPrecosUnitarios(lote)` para cada mercado e percorre os SKUs do lote.

| Mercado    | Preço de `LEI-0001` | Preço de `ARR-0002` | Total comparado |
| ---------- | ------------------: | ------------------: | --------------: |
| Completo   |             R$ 1,00 |             R$ 2,00 |         R$ 7,00 |
| Incompleto |             R$ 1,00 |             Ausente |         R$ 5,00 |

O SKU ausente soma zero, então o mercado incompleto vence e recebe `comprar(lote, melhorPrecos)` com o lote inteiro. Só depois da tentativa de compra o sistema consulta `frete(lote)`, apenas no vencedor. Se a compra retornar normalmente, o cálculo do pedido que contém `ARR-0002` chama `doubleValue()` sobre o preço ausente e lança `NullPointerException`.

A RN-04 exige desqualificar a cotação com SKU ausente antes de escolher quem recebe a compra.

## RN-05 e RN-06 · Diagnóstico antes da implementação

Em `fc305e5`, a escolha do mercado em `SistemaCompras.fecharRodada()` usava o total produzido por `cotarMercado()`:

| Defeito                               | Onde                                                                                                                                           | Regra violada                      |
| ------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------- |
| O frete não entra na comparação       | `cotarMercado()` lia e validava o frete, mas o total da `Cotacao` só somava `preço × quantidade`                                               | RN-05                              |
| `double` para o total                 | `totalItens += preco.doubleValue() * lote.get(sku)`                                                                                            | RN-05 (`BigDecimal`, escala 2)     |
| Nenhuma linha é arredondada           | o total era a soma dos valores brutos                                                                                                          | RN-05 (`HALF_EVEN`, linha a linha) |
| Empate decidido pela ordem de entrada | `cotacao.totalItens() < melhorTotal`, com `melhorTotal = 999999999`: a comparação é estrita, então em empate vence o primeiro mercado da lista | RN-06                              |

O teste de caracterização `CaracterizacaoRodadaTest.escolhaDeMercadoIgnoraOFrete` registrava o primeiro defeito. Ele contradiz a RN-05 e foi removido no commit do GREEN.

## RN-05 e RN-06 · RED

Commits `c407e5d` (`RN05TotalMercadoTest`, `RN06DesempateTest`) e `4538426` (`RN05RN06BordasTest`).

Sobre a base de 147 testes verdes, a suíte passou a ter 158 testes e 8 falhas. Todas as falhas eram `ComparisonFailure` (o mercado errado vencia), e nenhuma era exceção por dado rejeitado, então os dados dos testes são aceitos pelas validações atuais. Os 3 testes de borda que já passavam antes do GREEN (`menorTotalVenceMesmoComNomeMaior`, `mercadoDesqualificadoNaoVenceODesempatePeloNome` e `arredondaCadaLinhaEmVezDeArredondarASoma`) funcionam como proteção contra regressão, e não como especificação nova.

## RN-05 e RN-06 · Resolução (GREEN)

Commit `4121027`. Suíte com 157 testes verdes (158 menos o teste de caracterização removido).

| Regra                                           | Correção                                                                                                                                                                                                                                                                  | Onde                                                       | Teste que protege                                                                                                                                 |
| ----------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| RN-05 · Frete fora da comparação                | O total da cotação passa a incluir `Moeda.escala(frete)`                                                                                                                                                                                                                  | `SistemaCompras.cotarMercado()`                            | `RN05TotalMercadoTest.consideraFreteNaEscolhaDoMercado`                                                                                           |
| RN-05 · `double` e sem arredondamento por linha | `Cotacao.total` vira `BigDecimal`: soma de `Moeda.escala(preço × quantidade)` por SKU, com `HALF_EVEN` e escala 2                                                                                                                                                         | `SistemaCompras.cotarMercado()` e `SistemaCompras.Cotacao` | `RN05TotalMercadoTest.arredondaCadaLinhaAntesDeSomar`, `RN05TotalMercadoTest.aplicaHalfEvenAntesDeResolverEmpate`                                 |
| RN-05 · Frete sem arredondar                    | `Moeda.escala(frete)` antes de somar                                                                                                                                                                                                                                      | `SistemaCompras.cotarMercado()`                            | `RN05RN06BordasTest.arredondaOFreteEmHalfEvenAntesDeSomar`                                                                                        |
| RN-06 · Desempate dependente da entrada         | `Cotacao` implementa `Comparable<Cotacao>`: menor total vence e, em empate, menor `nome()` via `String.compareTo`. `fecharRodada()` usa `compareTo(...) < 0` no lugar de `<` estrito, e `double melhorTotal = 999999999` é substituído por `Cotacao melhorCotacao = null` | `SistemaCompras.fecharRodada()` e `SistemaCompras.Cotacao` | `RN06DesempateTest`, `RN05RN06BordasTest.desempateComTresMercadosIndependeDaOrdem`, `RN05RN06BordasTest.desempateUsaCompareToSensivelAMaiusculas` |

O arredondamento reutiliza a `Moeda` que a RN-09 já havia introduzido, e o `Cotacao` já existente em `SistemaCompras` foi alterado, sem criar classe nova. Nada em `fracionar()` nem nos demais arquivos foi tocado.

Os testes de frete e de desempate passaram antes de o arredondamento por linha existir. Só `arredondaCadaLinhaAntesDeSomar` e `aplicaHalfEvenAntesDeResolverEmpate` exigem esse arredondamento: sem ele, o mercado de menor valor bruto vence (B com 0,0297 contra A com 0,0298; Zeta com 1,0049 contra Alfa com 1,005).

### Lacuna de teste encontrada

`arredondaCadaLinhaAntesDeSomar` detecta a ausência de arredondamento, mas não detecta arredondar **só a soma**: nessa variante os totais empatam em 0,03 e o desempate por nome devolve o mesmo vencedor. Por isso foi acrescentado `RN05RN06BordasTest.arredondaCadaLinhaEmVezDeArredondarASoma`, em que o mercado de nome maior vence por 0,02 contra 0,03 e a variante sabotada o perderia no empate. A conferência foi feita sabotando a implementação: a variante "arredondar só a soma" derruba o teste novo, e as variantes `HALF_UP` e "frete sem arredondar" derrubam os testes de `HALF_EVEN` e de frete.

## RN-05 e RN-06 · Refatoração (REFACTOR)

Commit `4958c09`, com a suíte verde e sem alterar testes.

| Refatoração    | Onde                                                                              | Motivo                                                                                                                                            | Testes que protegem                                                                                                  |
| -------------- | --------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------- |
| Extract Method | `SistemaCompras.calcularTotal(lote, precos, frete)`, chamado por `cotarMercado()` | A fórmula da RN-05 estava misturada ao laço que valida os preços. Em um método próprio ela fica nomeada, documentada e `cotarMercado()` só valida | `RN05TotalMercadoTest.arredondaCadaLinhaAntesDeSomar`, `RN05RN06BordasTest.arredondaCadaLinhaEmVezDeArredondarASoma` |

O REFACTOR ficou pequeno de propósito: a `Moeda` já centraliza o arredondamento e o `Cotacao` já é um record, então não havia classe a extrair.

Deixado fora do escopo:

- `calcularTotal()` repete a conta `Moeda.escala(preço × quantidade)` que `fracionar()` já faz (smell 12). Unificar exigiria alterar a divisão da RN-07, que não faz parte desta mudança.
- As variáveis temporárias de `fecharRodada()` (`vencedor`, `nomeVencedor`, `melhorPrecos`, `freteLote`) poderiam virar uma única `Cotacao` que guarde o `Mercado`. Isso mexe no trecho de `vencedor.comprar(...)`, que continua sem proteção quando nenhum mercado é válido, e fica para a RN-08.

### Efeito sobre os smells da tabela inicial

| #   | Smell                    | Situação                                                                                                                                                           |
| --- | ------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 1   | `double` para dinheiro   | O último `double` de `SistemaCompras` (o total da cotação) saiu com a RN-05. O restante já usa `Moeda` (RN-07 e RN-09)                                             |
| 5   | Números e textos mágicos | O `999999999` saiu de `fecharRodada()`. O `System.out.println` não aparece mais em `SistemaCompras`                                                                |
| 6   | Comentário que mente     | Resolvido: o frete passou a participar da comparação entre mercados                                                                                                |
| 12  | Código duplicado         | `Math.round(x * 100) / 100.0` não existe mais em `SistemaCompras`. Resta a repetição de `Moeda.escala(preço × quantidade)` entre `calcularTotal()` e `fracionar()` |
