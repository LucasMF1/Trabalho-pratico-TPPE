# Relatório do grupo: Compras Coletivas de Supermercado

**Grupo:** _(nome do grupo)_
**Integrantes (8):** _(nome, matrícula, @usuário no Git)_

> Este relatório é o seu roteiro para a defesa oral. Preencha com **fatos verificáveis** (hashes de commit, nomes de testes). Ele não substitui o domínio individual do código.

## 1. Visão geral da arquitetura

_Em até 10 linhas: antes (o legado) e depois (suas classes e responsabilidades). Um diagrama simples é bem-vindo._

## 2. Code smells e refatorações

| # | Smell encontrado (nome do catálogo) | Onde estava | Refatoração aplicada (nome) | Teste que protegeu | Commit |
|---|---|---|---|---|---|
| 1 | Uso de `double` para dinheiro (Primitive Obsession) | `SistemaCompras.cotarMercado()`: `totalItens += preco.doubleValue() * ...` | Corrigido no GREEN: `BigDecimal` com `Moeda.escala` (mudança de comportamento, não é refatoração pura) | `RN05TotalMercadoTest.arredondaCadaLinhaAntesDeSomar` | `4121027` |
| 5 | Número mágico | `SistemaCompras.fecharRodada()`: `double melhorTotal = 999999999` | Substituído por `Cotacao melhorCotacao = null` (no GREEN) | `RN06DesempateTest.resultadoNaoDependeDaOrdemDosMercados` | `4121027` |
| 6 | Comentário que mente (Comments) | `fecharRodada()`: comentário dizia que o frete era somado depois, mas ele ficava fora da comparação | Corrigido no GREEN: o frete entra no total da cotação | `RN05TotalMercadoTest.consideraFreteNaEscolhaDoMercado` | `4121027` |
| — | Método longo (Long Method) | `SistemaCompras.cotarMercado()`: validação e cálculo do total no mesmo laço | Extract Method (`calcularTotal`) | `RN05TotalMercadoTest.arredondaCadaLinhaAntesDeSomar`, `RN05RN06BordasTest.arredondaCadaLinhaEmVezDeArredondarASoma` | `4958c09` |

## 3. TDD: regra por regra

| Regra | Teste(s) que a especificam | Commit vermelho (`test:`) | Commit verde (`feat:`/`fix:`) | Refatoração posterior |
|---|---|---|---|---|
| RN-01 | | | | |
| RN-02 | | | | |
| RN-03 | | | | |
| RN-04 | | | | |
| RN-05 | `RN05TotalMercadoTest` (`consideraFreteNaEscolhaDoMercado`, `arredondaCadaLinhaAntesDeSomar`, `aplicaHalfEvenAntesDeResolverEmpate`); `RN05RN06BordasTest` (`arredondaOFreteEmHalfEvenAntesDeSomar`, `arredondaCadaLinhaEmVezDeArredondarASoma`, `menorTotalVenceMesmoComNomeMaior`) | `c407e5d`, `4538426` | `4121027` | `4958c09`: Extract Method `calcularTotal` |
| RN-06 | `RN06DesempateTest` (`resultadoNaoDependeDaOrdemDosMercados`, `escolheNomeMenorMesmoQuandoMercadoVemDepois`); `RN05RN06BordasTest` (`desempateComTresMercadosIndependeDaOrdem`, `desempateUsaCompareToSensivelAMaiusculas`, `mercadoDesqualificadoNaoVenceODesempatePeloNome`) | `c407e5d`, `4538426` | `4121027` | Nenhuma: `compareTo` em `Cotacao` já estava simples |
| RN-07 | | | | |
| RN-08 | | | | |
| RN-09 | | | | |
| RN-10 | | | | |
| RN-11 | | | | |
| RN-12 | | | | |

## 4. Defesas: técnica, lugar, ataque e teste

| Técnica defensiva | Onde foi aplicada | Problema que evita | Teste que ataca a defesa | Custo / efeito colateral |
|---|---|---|---|---|
| Barricada | | | | |
| Fail fast / pré-condição | | | | |
| Asserção | | | | |
| Exceção com contexto | | | | |
| Cópia defensiva / imutabilidade | | | | |
| `try-with-resources` | | | | |
| Consulta parametrizada | | | | |
| Log seguro | | | | |

## 5. Onde NÃO aplicamos defesa (e por quê)

`Cotacao.compareTo` não verifica se `nome` é nulo. `cotarMercado()` já desqualifica mercados com nome nulo ou em branco antes de criar a `Cotacao`, então o `compareTo` só vê nomes válidos. Repetir a checagem ali seria defesa em excesso.

## 6. Decisões difíceis e divergências do grupo

_Pelo menos duas decisões em que houve discordância, as alternativas e o critério usado._

## 7. Limitações conhecidas

- A conta `Moeda.escala(preço × quantidade)` existe em dois lugares (`calcularTotal` e `fracionar`). Hoje as duas dão o mesmo resultado, mas uma mudança futura precisa lembrar de alterar as duas.
- `fecharRodada()` continua chamando `vencedor.comprar(...)` sem proteger o caso em que nenhum mercado é válido (RN-08).

## 8. Quem fez o quê

| Integrante | Principais contribuições (commits, testes, partes do código) |
|---|---|
| João Victor Mello da Costa Bruno | Commits na branch rn05-rn06-sobre-main cobrindo as etapas do TDD que atendem à RN05 e a RN06. Testes na etapa RED: consideraFreteNaEscolhaDoMercado, arredondaCadaLinhaAntesDeSomar, aplicaHalfEvenAntesDeResolverEmpate, resultadoNaoDependeDaOrdemDosMercados, escolheNomeMenorMesmoQuandoMercadoVemDepois, arredondaOFreteEmHalfEvenAntesDeSomar, desempateComTresMercadosIndependeDaOrdem, desempateUsaCompareToSensivelAMaiusculas, mercadoDesqualificadoNaoVenceODesempatePeloNome, menorTotalVenceMesmoComNomeMaior, arredondaCadaLinhaEmVezDeArredondarASoma. Alterações realizadas no SistemaCompras.java durante as etapas GREEN e REFACTOR: record Cotacao, cotarMercado(), fecharRodada(), calcularTotal() |
