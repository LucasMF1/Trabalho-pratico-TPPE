# Trabalho-pratico-TPPE

Material do trabalho prático de Técnicas de Programação para Plataformas Emergentes (FGA-0242).

Todo o conteúdo original está em [`trabalhoPratico/`](trabalhoPratico/):

- [Enunciado e regras](trabalhoPratico/README.md)
- [Modelo de relatório](trabalhoPratico/RELATORIO-modelo.md)
- [Código Java e testes](trabalhoPratico/src/)
- [Instruções das bibliotecas](trabalhoPratico/libs/LEIAME.txt)
- Scripts de compilação (`build.sh`) e execução dos testes (`test.sh`).

## Origem

Importado de [andrelanna/fga0242 — trabalhoPratico](https://github.com/andrelanna/fga0242/tree/master/trabalhoPratico), branch `master`, commit `fe41702af6b845e24051152caca1aff1f14c00f4`.
Os arquivos dessa pasta foram preservados sem alterações.

## Compilar e testar

Use o JDK 17 e coloque os arquivos JAR indicados em `trabalhoPratico/libs/LEIAME.txt` na pasta `trabalhoPratico/libs/`. As bibliotecas não estão incluídas no repositório de origem.

```bash
cd trabalhoPratico
./build.sh
./test.sh
```

# Diagnóstico de Code Smells — SistemaCompras (Etapa RED do TDD)

## 1. Objetivo

Este documento registra os principais maus-cheiros encontrados na implementação legado do sistema, antes das refatorações referentes às regras RN-05 e RN-06.

O registro serve como referência para a etapa de refatoração do ciclo TDD, permitindo identificar os problemas existentes e justificar as melhorias realizadas.

## 2. Maus-cheiros identificados

### CS-01 — Método Longo

- **Arquivo:** `src/main/java/supercompras/SistemaCompras.java`
- **Método:** `fecharRodada()`
- **Descrição:** O método concentra diversas responsabilidades em um método só: agrupar pedidos, solicitar cotações, calcular totais, selecionar o mercado vencedor, efetuar compras e persistir os pedidos.
- **Consequência:** Dificulta a compreensão, manutenção e testabilidade do código.
- **Refatoração planejada:** Separar as responsabilidades em métodos menores e especializados.

### CS-02 — Obsessão por Primitivos

- **Arquivo:** `src/main/java/supercompras/SistemaCompras.java`
- **Local:** Cálculo dos valores das cotações.
- **Descrição:** Utilização de `double` para representar e calcular valores monetários.
- **Consequência:** Pode introduzir imprecisões nos cálculos e dificultar a aplicação das regras de arredondamento financeiro.
- **Refatoração planejada:** Utilizar `BigDecimal` e aplicar `RoundingMode.HALF_EVEN`, conforme a RN-05.

### CS-03 — Número Mágico

- **Arquivo:** `src/main/java/supercompras/SistemaCompras.java`
- **Método:** `fecharRodada()`
- **Local:** Inicialização de `melhorTotal` com `999999999`.
- **Descrição:** Utilização de um valor arbitrário como limite inicial para comparação dos totais.
- **Consequência:** O significado do valor não é evidente e a solução depende de uma suposição sobre o limite máximo de uma compra.
- **Refatoração planejada:** Utilizar uma estratégia de seleção que não dependa de um limite numérico arbitrário.

### CS-04 — Dados Globais

- **Arquivo:** `src/main/java/supercompras/SistemaCompras.java`
- **Local:** Atributo estático `contador`.
- **Descrição:** O contador é compartilhado entre todas as instâncias de `SistemaCompras`.
- **Consequência:** Pode provocar dependência entre execuções e dificultar o isolamento dos testes.
- **Refatoração planejada:** Avaliar a necessidade do estado compartilhado e restringir seu escopo, sem alterar a API pública congelada.

### CS-05 — Mudança Divergente

- **Arquivo:** `src/main/java/supercompras/SistemaCompras.java`
- **Local:** Atributos públicos `mercados`, `repo` e `listas`.
- **Descrição:** O estado interno da classe pode ser acessado e modificado diretamente por outras classes.
- **Consequência:** Reduz o controle sobre as alterações de estado e aumenta o acoplamento.
- **Refatoração planejada:** Avaliar formas de proteger o estado interno sem modificar assinaturas públicas exigidas pelo contrato.

### CS-06 — Broad Exception Handling

- **Arquivo:** `src/main/java/supercompras/SistemaCompras.java`
- **Método:** `fecharRodada()`
- **Local:** Bloco que captura `Throwable`.
- **Descrição:** A captura de `Throwable` intercepta tanto exceções de aplicação quanto erros graves da JVM.
- **Consequência:** Pode esconder falhas inesperadas e dificultar o diagnóstico de problemas.
- **Refatoração planejada:** Capturar somente as exceções esperadas e tratar adequadamente as falhas de comunicação com os mercados.

### CS-07 — Inveja de funcionalidade

- **Arquivo:** `src/main/java/supercompras/SistemaCompras.java`
- **Método:** `fecharRodada()`
- **Descrição:** A coordenação da rodada está misturada com os detalhes de cálculo monetário e seleção do mercado vencedor.
- **Consequência:** Alterações nas regras de cálculo ou seleção afetam um método que já possui muitas responsabilidades.
- **Refatoração planejada:** Isolar o cálculo do total e a seleção do mercado em operações específicas.

### CS-08 — Implementação Incompleta (Comentários ou Generalização Especulativa)

- **Arquivo:** `src/main/java/supercompras/SistemaCompras.java`
- **Método:** `fecharRodada()`
- **Local:** Comentário `// frete a gente soma depois`.
- **Descrição:** O comentário evidencia que o frete não era incluído no cálculo utilizado para selecionar o mercado vencedor.
- **Consequência:** O mercado escolhido pode não ser aquele que oferece o menor custo total, contrariando a RN-05.
- **Refatoração planejada:** Incluir o frete no total de cada mercado, aplicando o arredondamento especificado pela regra de negócio.

## 3. Relação com as etapas TDD

| Etapa | Objetivo |
|---|---|
| RED | Registrar os testes que demonstram as falhas da implementação legada nas RN-05 e RN-06. |
| GREEN | Implementar a solução mínima para fazer os testes passarem. |
| REFACTOR | Melhorar a estrutura interna, reduzindo os maus-cheiros identificados sem alterar a API pública e comportamento do código. |
