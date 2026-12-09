# Compras Coletivas de Supermercado

Trabalho prático de **Técnicas de Programação para Plataformas Emergentes** (FGA-0242).

Refatoração de um sistema legado de compras coletivas para ficar correto, testado e defensivo, **sem quebrar a API pública congelada**. Vários compradores enviam listas; a cada rodada o sistema cota os mercados, escolhe o mais barato, compra, divide os custos de forma justa e persiste os pedidos.

> **Status:** 12 de 12 regras de negócio implementadas, **173 testes verdes**.

## Como funciona

Cada rodada passa por este fluxo:

```mermaid
flowchart LR
    A[receberLista] -->|valida na fronteira| B[fecharRodada]
    B --> C[monta o lote]
    C --> D[cota os mercados]
    D --> E[escolhe o menor total<br/>com frete, desempate por nome]
    E --> F[compra com fail-over]
    F --> G[fraciona pelo maior resto]
    G --> H[persiste os pedidos]
    H --> I[ResultadoRodada]
```

1. **`receberLista`** valida o comprador e a lista numa barreira de entrada e guarda uma cópia imutável.
2. **`fecharRodada`** consolida o lote, cota cada mercado, escolhe o de **menor total** (preço × quantidade + frete, arredondado por linha em `HALF_EVEN`; empate pelo menor nome), **compra** percorrendo do mais barato ao mais caro com fail-over, **fraciona** o custo entre os compradores pelo método do maior resto e **persiste** cada pedido numa transação.
3. Devolve um **`ResultadoRodada`** imutável com o mercado vencedor, o protocolo e os pedidos.

## Onde está cada coisa

```
trabalhoPratico/
├── README.md              enunciado e regras (do professor)
├── RELATORIO.md           relatório do grupo (smells, TDD, defesas, autoria)
├── SMELLS.md              catálogo de code smells encontrados
├── build.sh / test.sh     compilar e rodar os testes
├── libs/LEIAME.txt        bibliotecas permitidas (H2, JUnit, Hamcrest)
└── src/
    ├── main/java/supercompras/   código
    └── test/java/supercompras/   testes do grupo
```

Classes principais (em `src/main/java/supercompras/`):

| Arquivo | Papel |
| ------- | ----- |
| `SistemaCompras` | Orquestra a rodada (recebe listas, cota, compra, fraciona, persiste). Contém os records internos `Cotacao` e `Fracionamento`. |
| `ValidadorEntrada` | Barreira de entrada: valida comprador, SKU e quantidade e devolve cópia imutável. |
| `Moeda` | Dinheiro em `BigDecimal` escala 2, arredondamento `HALF_EVEN`. |
| `Mercado` / `PedidoRepositorio` | Interfaces do contrato (sistemas externos). |
| `PedidoRepositorioJdbc` | Persistência em H2 com `PreparedStatement`, `try-with-resources` e transação. |
| `Pedido` / `ResultadoRodada` | Resultados imutáveis da rodada. |
| `*Exception` | Exceções do contrato (`MercadoIndisponivel`, `EntradaInvalida`, `SemCotacaoValida`, `CompraNaoRealizada`, `Persistencia`). |

A API pública (interfaces, classes e exceções acima) é **congelada** e verificada pelo `ContratoApiTest`.

## Regras de negócio

| RN | O que garante |
| -- | ------------- |
| RN-01 | Formato do identificador do comprador e log de rejeição seguro |
| RN-02 | Validação da lista (SKU, quantidade, limites) e cópia defensiva |
| RN-03 | Consolidação do lote, entregue imutável aos mercados |
| RN-04 | Cotação por mercado, desqualificando mercados inválidos |
| RN-05 | Total do mercado com frete, arredondando cada linha em `HALF_EVEN` |
| RN-06 | Desempate pelo menor nome de mercado |
| RN-07 | Fracionamento do custo pelo método do maior resto (em centavos) |
| RN-08 | Compra com fail-over, parando na primeira bem-sucedida |
| RN-09 | Todo valor monetário em `BigDecimal` escala 2 |
| RN-10 | Encerramento da rodada e tolerância a falhas de persistência |
| RN-11 | Segurança: consultas parametrizadas e logs sem injeção |
| RN-12 | Robustez: transação, `try-with-resources` e retornos imutáveis |

Detalhes de cada regra no [enunciado](trabalhoPratico/README.md); evidências (commits e testes) no [relatório do grupo](trabalhoPratico/RELATORIO.md).

## Compilar e testar

Requer **JDK 17**. Baixe os JAR indicados em [`trabalhoPratico/libs/LEIAME.txt`](trabalhoPratico/libs/LEIAME.txt) para `trabalhoPratico/libs/` (não são versionados).

```bash
cd trabalhoPratico
./build.sh
./test.sh
```

## Origem

Importado de [andrelanna/fga0242 — trabalhoPratico](https://github.com/andrelanna/fga0242/tree/master/trabalhoPratico) (commit `fe41702`). O enunciado em `trabalhoPratico/README.md` foi preservado sem alterações.

## Apresentacao

A apresentacao está disponivel [aqui](https://youtu.be/SY_aVlj5mlY)
