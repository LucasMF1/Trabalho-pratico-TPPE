# Relatório do grupo: Compras Coletivas de Supermercado

**Integrantes (8):**

| Nome | Matrícula | @usuário no Git |
| ---- | --------- | --------------- |
| Vitor Valerio Hoffmann | 222006211 | @vitor-hoffmann |
| Lucas Monteiro Freitas | 231035446 | @LucasMF1 |
| Brenda Beatriz Maciel da Silva | 231011963 | @brwnds |
| João Victor Mello da Costa Bruno | 232027485 | @Chaotzuu |
| Ana Luiza Pfeilsticker | 222015060 | @ana-pfeilsticker |
| Eric Akio Lages Nishimura | 190105895 | @eric-kingu |
| Nathan Batista Santos | 222006285 | @Nathan-bs |
| Ryan Augusto Brandão Salles | 221008436 | @RA-Salles |

> Este relatório é o roteiro para a defesa oral. As evidências abaixo são fatos verificáveis (hashes de commit e nomes de testes reais). Ele não substitui o domínio individual do código.

## 1. Visão geral da arquitetura

**Antes (legado).** Uma única classe `SistemaCompras` fazia tudo: recebia listas sem validar, escolhia o mercado comparando `double` e ignorando o frete, dividia o frete igualmente entre os compradores, montava os pedidos e persistia concatenando SQL em string. Campos públicos, estado estático (`contador`), `double` para dinheiro, método longo e comentários desatualizados.

**Depois.** A entrada passa por uma barreira (`ValidadorEntrada`) que valida comprador, SKU e quantidade e devolve uma cópia defensiva imutável. O dinheiro vive num tipo próprio (`Moeda`, `BigDecimal` escala 2, HALF_EVEN). A cotação virou um `record Cotacao` que conhece o total com frete e sabe se comparar (RN-05/06). O fracionamento usa o método do maior resto em centavos (RN-07). A compra percorre as cotações da mais barata para a mais cara com fail-over (RN-08). A persistência (`PedidoRepositorioJdbc`) usa `PreparedStatement`, `try-with-resources` e transação (RN-11/12), e os resultados (`Pedido`, `ResultadoRodada`) devolvem coleções imutáveis.

O contrato público da seção 5 do enunciado foi mantido intacto (`ContratoApiTest` garante que continua compilando).

## 2. Code smells e refatorações

| # | Smell encontrado (nome do catálogo) | Onde estava | Refatoração aplicada (nome) | Teste que protegeu | Commit |
| --- | --- | --- | --- | --- | --- |
| 1 | Uso de `double` para dinheiro (Primitive Obsession) | `SistemaCompras.cotarMercado()`: `totalItens += preco.doubleValue() * ...` | Corrigido no GREEN: `BigDecimal` com `Moeda.escala` (mudança de comportamento, não é refatoração pura) | `RN05TotalMercadoTest.arredondaCadaLinhaAntesDeSomar` | `4121027` |
| 2 | Primitive Obsession (dinheiro) no fracionamento e nos valores do pedido | `SistemaCompras.fecharRodada()`: cálculo dos valores com `double`/`Math.round` | Extract Class `Moeda` (escala 2, HALF_EVEN) | `RN09ValoresTest.valoresExpostosTemEscalaDois`, `aplicaHalfEvenNoValorDoSku` | `6b4f5be`, `c9cd49b` |
| 3 | Número mágico | `SistemaCompras.fecharRodada()`: `double melhorTotal = 999999999` | Substituído por `Cotacao melhorCotacao = null` (no GREEN) | `RN06DesempateTest.resultadoNaoDependeDaOrdemDosMercados` | `4121027` |
| 4 | Comentário que mente (Comments) | `fecharRodada()`: comentário dizia que o frete era somado depois, mas ele ficava fora da comparação | Corrigido no GREEN: o frete entra no total da cotação | `RN05TotalMercadoTest.consideraFreteNaEscolhaDoMercado` | `4121027` |
| 5 | Método longo (Long Method) na cotação | `SistemaCompras.cotarMercado()`: validação e cálculo do total no mesmo laço | Extract Method (`calcularTotal`) | `RN05TotalMercadoTest.arredondaCadaLinhaAntesDeSomar`, `RN05RN06BordasTest.arredondaCadaLinhaEmVezDeArredondarASoma` | `4958c09` |
| 6 | Método longo (Long Method) no fechamento | `SistemaCompras.fecharRodada()`: cotava, comprava, fracionava e persistia no mesmo método | Extract Method (`selecionarCompraComFailover`, `fracionar`, `encerrarRodadaComSucesso`) | `CompraFailoverTest.*`, `FracionamentoTest.*` | `e83d685`, `9423488` |
| 7 | Exposição de estruturas internas (Inappropriate Intimacy) | `Pedido.getItens()`/`getValoresPorSku()` e `ResultadoRodada.getPedidos()` devolviam coleções mutáveis | Encapsulamento com `Collections.unmodifiable*` | `CaracterizacaoPersistenciaTest.getPedidosNaoAceitaAlteracao`, `getItensNaoAceitaAlteracao`, `getValoresPorSkuNaoAceitaAlteracao` | `f82de3a` |
| 8 | SQL por concatenação de string (risco de injeção) | `PedidoRepositorioJdbc`: montava SQL com `+` | Consultas parametrizadas (`PreparedStatement`) | `RN11SegurancaTest.buscaComInjecaoNaoAlteraOBanco`, `mercadoEProtocoloComAspasESqlVoltamIdenticos` | `3cf2e6d`, `ba8e495` |
| 9 | Entrada sem validação / `null` como sinal | `SistemaCompras.receberLista()`: aceitava qualquer mapa e usava `return` em caso de nulo | Extract Class `ValidadorEntrada` (barreira na fronteira) | `ValidacaoListaTest.*`, `ListaNaoConfiavelTest.*` | `2a85d84`, `d48d34e`, `545fb7e` |

## 3. TDD: regra por regra

| Regra | Responsável | Teste(s) que a especificam | Commit vermelho (`test:`) | Commit verde (`feat:`/`fix:`) | Refatoração posterior |
| ----- | ----------- | -------------------------- | ------------------------- | ----------------------------- | --------------------- |
| RN-01 | Brenda | `ValidacaoCompradorTest` (20 casos, p.ex. `rejeitaCompradorNulo`, `rejeitaCompradorComAcento`, `aceitaCompradorNosLimitesDoFormato`); `LogRejeicaoCompradorTest` (`registraRejeicaoEmLogWarning`, `logDaRejeicaoNaoRepeteAEntradaBruta`) | `2d435f7`, `c43659d` | `bc2d49f` | `309d63c`: Extract Method `validarComprador` |
| RN-02 | Brenda | `ValidacaoListaTest` (SKU/quantidade/limites); `ListaUnicaPorRodadaTest`; `ListaNaoConfiavelTest` (mapa hostil); `LogRejeicaoListaTest` | `cc5c24a`, `8a12fde`, `7efb0f8`, `1fe0308`, `7ae2549` | `2a85d84`, `d78720a`, `88064c4`, `59ca987`, `1c1d178` | `d48d34e`, `38f3450`, `545fb7e`: Extract Method / Extract Class `ValidadorEntrada` |
| RN-03 | Lucas | `LoteTest.cotacaoRecebeLoteConsolidadoEImutavel` | `726a0ca` | `84d627b` | `5784272`: Extract Method (montagem do lote) |
| RN-04 | Lucas | `CotacaoTest` (desqualifica nome/preço/frete inválidos, preserva precisão, ignora SKU extra, fail por mercado) | `82d32a4` | `4640ff9` | `7d85984`: Extract Method (cotação por mercado) |
| RN-05 | João | `RN05TotalMercadoTest` (`consideraFreteNaEscolhaDoMercado`, `arredondaCadaLinhaAntesDeSomar`, `aplicaHalfEvenAntesDeResolverEmpate`); `RN05RN06BordasTest` (`arredondaOFreteEmHalfEvenAntesDeSomar`, `arredondaCadaLinhaEmVezDeArredondarASoma`, `menorTotalVenceMesmoComNomeMaior`) | `c407e5d`, `4538426` | `4121027` | `4958c09`: Extract Method `calcularTotal` |
| RN-06 | João | `RN06DesempateTest` (`resultadoNaoDependeDaOrdemDosMercados`, `escolheNomeMenorMesmoQuandoMercadoVemDepois`); `RN05RN06BordasTest` (`desempateComTresMercadosIndependeDaOrdem`, `desempateUsaCompareToSensivelAMaiusculas`, `mercadoDesqualificadoNaoVenceODesempatePeloNome`) | `c407e5d`, `4538426` | `4121027` | Nenhuma: `compareTo` em `Cotacao` já estava simples |
| RN-07 | Ana | `FracionamentoTest` (`reparteLinhaDoLotePeloMaiorRestoComoNoApendice`, `reparteFreteProporcionalAoSubtotalPeloMaiorResto`, `somaDosTotaisDosPedidosIgualAoTotalLote`, `empateDeRestoPriorizaMenorIdentificadorDeComprador`) | `e9d70ef` | `18176a8` | `9423488`: Extract Method (fracionamento e conversão de centavos) |
| RN-08 | Ana | `CompraFailoverTest` (`fazFailoverParaProximoQuandoCompraDoMaisBaratoFalha`, `naPrimeiraCompraOkParaENuncaCompraEmDoisMercados`, `semNenhumaCotacaoValidaLancaSemCotacaoValidaException`, `todasComprasFalhamLancaCompraNaoRealizadaEMantemListasPendentes`, `propagaErrorDaCompraSemCapturar`) | `0e06000` | `d266839` | `e83d685`: Extract Method `selecionarCompraComFailover` |
| RN-09 | Vitor | `RN09ValoresTest` (`valoresExpostosTemEscalaDois`, `aplicaHalfEvenNoValorDoSku`, `idEhProtocoloMaisComprador`, `pedidosVemOrdenadosPorComprador`) | `ec2b07c` | `6b4f5be` | `c9cd49b`: Extract Class `Moeda` |
| RN-10 | Ryan (persistência) + Vitor (mensagem/supressão) | `RN10fimRodadaPersistenciaTest` (`rodadaSemListasLancaEstadoIlegal`, `fecharDuasVezesSeguidasLancaEstadoIlegal`, `falhaDeUmPedidoNaoImpedeOsDemais`, `mensagemDaExcecaoContemProtocoloEMercado`, `causaDaExcecaoEaPrimeiraFalhaOriginal`, `variasFalhasGeramUmaUnicaExcecaoComAsDemaisSuprimidas`) | `fcdf773`, `b934268`, `38994b9`, `2f90269` | `3eb992d`, `5666878`, `3e26923`, `4159174` | `acf6307`, `b1d5c9a`, `5922fba`: ajustes |
| RN-11 | Nathan | `RN11SegurancaTest` (`buscaComInjecaoNaoDevolvePedidosDeOutros`, `buscaComInjecaoNaoAlteraOBanco`, `buscaComIdForaDoFormatoNaoDevolvePedidoMesmoQueExista`, `logNaoTemQuebraDeLinhaNemNomeBrutoDeMercadoHostil`) | `979a2c1` | `3cf2e6d` | `ba8e495`, `f085aa1`: Extract Method/Constant e `PreparedStatement` no esquema |
| RN-12 | Eric | `CaracterizacaoPersistenciaTest` (imutabilidade: `getPedidosNaoAceitaAlteracao`, `pedidoLidoDoBancoTemItensEValoresImutaveis`; robustez: `falhaAoGravarItensDesfazOPedido`, `autocommitLigadoContinuaLigadoAposFalhaAoSalvar`, `salvarFechaTodosOsRecursos`) | `cb5d7b0` | `ad19e24`, `f82de3a` | `e147216`, `c09154d`: Extract Method (transação e leitura de itens) |

## 4. Defesas: técnica, lugar, ataque e teste

| Técnica defensiva | Onde foi aplicada | Problema que evita | Teste que ataca a defesa | Custo / efeito colateral |
| ----------------- | ----------------- | ------------------ | ------------------------ | ------------------------ |
| Barricada | `ValidadorEntrada` na fronteira de `receberLista` (RN-01/02) | Dados inválidos ou hostis entrando no sistema | `ListaNaoConfiavelTest.mapaQueMenteOTamanhoERejeitado`, `mapaQueNuncaTerminaDeIterarERejeitado` | Uma cópia defensiva por lista recebida |
| Fail fast / pré-condição | `receberLista` rejeita na hora; `fecharRodada` lança `IllegalStateException` sem listas (RN-10) | Processar rodada ou lista em estado inválido | `ValidacaoCompradorTest.rejeitaCompradorNulo`, `RN10fimRodadaPersistenciaTest.rodadaSemListasLancaEstadoIlegal` | Chamador precisa tratar a exceção |
| Asserção | Não usamos `assert` da JVM: as condições de fronteira viram exceção (ficam sempre ligadas). Ver seção 5 | — | — | — |
| Exceção com contexto | `PersistenciaException` com protocolo e mercado (RN-10); `SemCotacaoValidaException`/`CompraNaoRealizadaException` (RN-08); `EntradaInvalidaException` sem vazar o valor (RN-01/02) | Falha silenciosa e impossibilidade de reconciliar | `RN10fimRodadaPersistenciaTest.mensagemDaExcecaoContemProtocoloEMercado`, `CompraFailoverTest.semNenhumaCotacaoValidaLancaSemCotacaoValidaException` | Mensagem de entrada inválida é genérica de propósito (não repete o valor) |
| Cópia defensiva / imutabilidade | Cópia única imutável da lista (RN-02); lote imutável (RN-03); `Map.copyOf` dos preços (RN-04/08); retornos `unmodifiable` (RN-12) | Aliasing e alteração de estado interno por fora | `ListaNaoConfiavelTest.alterarAListaDepoisDeEnviarNaoMudaOPedido`, `CaracterizacaoPersistenciaTest.getPedidosNaoAceitaAlteracao`, `CompraFailoverTest.entregaLoteEPrecosImutaveisSomenteComSkusDoLote` | Cópias extras em memória |
| `try-with-resources` | `PedidoRepositorioJdbc` (conexões, statements, result sets) (RN-12) | Vazamento de recursos de banco em caso de falha | `CaracterizacaoPersistenciaTest.salvarComFalhaNosItensFechaTodosOsRecursos`, `buscarFechaTodosOsRecursosInclusiveResultSets` | — |
| Consulta parametrizada | `PedidoRepositorioJdbc` com `PreparedStatement` (RN-11) | Injeção de SQL | `RN11SegurancaTest.buscaComInjecaoNaoAlteraOBanco`, `mercadoEProtocoloComAspasESqlVoltamIdenticos` | — |
| Log seguro | `ValidadorEntrada.rejeitar` (WARNING, uma linha, sem o valor) (RN-01/02); logs do repositório (RN-11) | Log injection e vazamento de entrada bruta | `LogRejeicaoCompradorTest.logDaRejeicaoNaoRepeteAEntradaBruta`, `logDaRejeicaoTemUmaUnicaLinha`, `RN11SegurancaTest.logNaoTemQuebraDeLinhaNemNomeBrutoDeMercadoHostil` | Mensagens de log menos detalhadas (de propósito) |

## 5. Onde NÃO aplicamos defesa (e por quê)

- `Cotacao.compareTo` não verifica se `nome` é nulo. `cotarMercado()` já desqualifica mercados com nome nulo ou em branco antes de criar a `Cotacao`, então o `compareTo` só vê nomes válidos. Repetir a checagem ali seria defesa em excesso.
- Não usamos `assert` da JVM. Asserções podem ser desligadas em produção (sem `-ea`), e as condições que nos interessam são de fronteira (entrada do usuário e estado da rodada), que devem falhar sempre. Por isso viraram exceções, não asserções.

## 6. Decisões difíceis e divergências do grupo

- **Um único helper de dinheiro (`Moeda`) em vez de dois.** Durante a RN-05/06 chegou a existir uma classe paralela (`Dinheiro`) duplicando o arredondamento. Mantivemos só a `Moeda` (já criada na RN-09), reaproveitada também pelo fracionamento. Alternativa descartada: deixar cada frente com seu próprio helper. Critério: evitar código duplicado e uma segunda fonte de verdade sobre arredondamento.
- **Escopo do `catch` ao salvar pedidos (RN-10).** Discutimos capturar `Exception` ou só `PersistenciaException` no laço de salvamento. Ficamos com `PersistenciaException`, que é o que o contrato do repositório lança. Critério: tolerar a falha de persistência prevista sem mascarar erros de programação (como `NullPointerException`), que devem estourar.
- **Aposentar testes de caracterização quando a regra mudou de propósito.** A RN-05 (frete passa a contar na escolha do mercado) e a RN-08 (passa a existir fail-over) contrariam o comportamento que o legado tinha. Em vez de manter os testes de caracterização que fixavam o comportamento antigo (`escolhaDeMercadoIgnoraOFrete`, `naoFazFailoverEDeixaProtocoloNulo`), nós os substituímos pelo teste da nova regra **no mesmo commit** que muda o comportamento. Critério: teste de caracterização serve de rede durante a refatoração; quando a regra muda de propósito, ele deixa de valer e é trocado pelo teste da regra.
- **Refazer a RN-05/06 sobre a main atual em vez de mesclar a branch divergente.** A primeira branch da RN-05/06 partia de um ponto antigo (antes da RN-07) e trazia arquivos paralelos (`Dinheiro`, uma segunda `Cotacao`). Em vez de mesclá-la (o que reverteria RN-07/09), refizemos a mudança sobre a main, mexendo só na seleção do mercado e reaproveitando `Moeda` e a `Cotacao` já existentes. Critério: não reverter trabalho já integrado e manter uma única implementação de cada conceito.

## 7. Limitações conhecidas

- A conta `Moeda.escala(preço × quantidade)` aparece em dois lugares (`calcularTotal`, para o total do mercado, e `fracionar`, para o valor por comprador). Hoje as duas dão o mesmo resultado, mas uma mudança futura precisa lembrar de alterar as duas.
- `SistemaCompras` ainda tem campos públicos (`mercados`, `repo`, `listas`) e o contador estático (`contador`), herdados do contrato/legado. Não foram encapsulados para não quebrar a API congelada.

## 8. Quem fez o quê

| Integrante | Principais contribuições (commits, testes, partes do código) |
| ---------- | ------------------------------------------------------------ |
| Vitor Valerio Hoffmann | Frente A (rede de segurança): dublês de mercado e repositório em memória (`ce4d313`), testes de caracterização do legado (`7acaa6f`) e registro dos code smells (`f8f9f14`). RN-09: valores monetários em `BigDecimal` escala 2 e pedidos ordenados — `RN09ValoresTest` (RED `ec2b07c`, GREEN `6b4f5be`, REFACTOR `c9cd49b`, Extract Class `Moeda`). RN-10: correção da mensagem da `PersistenciaException` (protocolo e mercado) e supressão das demais falhas (`2f90269`, `4159174`). |
| Lucas Monteiro Freitas | Montagem do projeto/legado (`581a4fd`, `772e660`). RN-03 (lote consolidado e imutável): `LoteTest` (RED `726a0ca`, GREEN `84d627b`, REFACTOR `5784272`). RN-04 (cotação como sistema externo, desqualificação e cópia de preços): `CotacaoTest` (RED `82d32a4`, GREEN `4640ff9`, REFACTOR `7d85984`). Documentou os smells (`69cbe93`, `59f153a`). |
| Brenda Beatriz Maciel da Silva | RN-01 (formato do comprador e log seguro): `ValidacaoCompradorTest`, `LogRejeicaoCompradorTest` (RED `2d435f7`/`c43659d`, GREEN `bc2d49f`, REFACTOR `309d63c`). RN-02 (barreira de validação da lista, lista única por rodada, mapa hostil, log): `ValidacaoListaTest`, `ListaUnicaPorRodadaTest`, `ListaNaoConfiavelTest`, `LogRejeicaoListaTest`, culminando na Extract Class `ValidadorEntrada` (`545fb7e`). |
| João Victor Mello da Costa Bruno | RN-05 e RN-06. Testes RED: `consideraFreteNaEscolhaDoMercado`, `arredondaCadaLinhaAntesDeSomar`, `aplicaHalfEvenAntesDeResolverEmpate`, `resultadoNaoDependeDaOrdemDosMercados`, `escolheNomeMenorMesmoQuandoMercadoVemDepois`, `arredondaOFreteEmHalfEvenAntesDeSomar`, `desempateComTresMercadosIndependeDaOrdem`, `desempateUsaCompareToSensivelAMaiusculas`, `mercadoDesqualificadoNaoVenceODesempatePeloNome`, `menorTotalVenceMesmoComNomeMaior`, `arredondaCadaLinhaEmVezDeArredondarASoma` (`c407e5d`, `4538426`). GREEN `4121027` (frete no total, HALF_EVEN por linha, desempate por nome) e REFACTOR `4958c09` (Extract Method `calcularTotal`). Alterações em `SistemaCompras.java`: `record Cotacao`, `cotarMercado()`, `fecharRodada()`, `calcularTotal()`. |
| Ana Luiza Pfeilsticker | RN-07 (fracionamento pelo método do maior resto): `FracionamentoTest` (RED `e9d70ef`, GREEN `18176a8`, REFACTOR `9423488` — Extract Method `fracionar`/conversão de centavos). RN-08 (compra com fail-over e exceções de rodada): `CompraFailoverTest` (RED `0e06000`, GREEN `d266839`, REFACTOR `e83d685` — Extract Method `selecionarCompraComFailover`). |
| Eric Akio Lages Nishimura | RN-12 (robustez e imutabilidade): `CaracterizacaoPersistenciaTest` — imutabilidade dos resultados e robustez do repositório (RED `cb5d7b0`, GREEN `ad19e24` e `f82de3a` — `try-with-resources`, transação e retornos imutáveis; REFACTOR `e147216`, `c09154d` — extrair transação e leitura de itens). |
| Nathan Batista Santos | RN-11 (segurança e logs no repositório JDBC): `RN11SegurancaTest` — injeção de SQL e log seguro (RED `979a2c1`, GREEN `3cf2e6d` — consultas parametrizadas e validação do id na busca; REFACTOR `ba8e495`, `f085aa1` — extrair constantes/métodos e `PreparedStatement` no esquema). |
| Ryan Augusto Brandão Salles | RN-10 (encerramento da rodada e falhas de persistência): dublê de repositório que falha (`fcdf773`), `IllegalStateException` sem listas (`b934268`), comportamento de encerramento e salvamento tolerante a falha, exceção única (`3eb992d`, `38994b9`, `5666878`, `3e26923`, `acf6307`, `b1d5c9a`, `5922fba`). |
