# 4.3. A disputa de lances automáticos

## O problema

Duas pessoas definem um valor máximo, e o sistema cobre os lances por elas. O código fazia isso como em uma sala de leilão: um passo de
cada vez.

```text
110 ana, 120 bia, 130 ana, 140 bia, 150 ana ...
```

Cada passo lia o leilão e pedia o aceite: duas chamadas HTTP. Para a disputa não durar para sempre, ela parava depois de 25 passos. Com
um incremento de 10, máximos de 1500 e 2000 pediam bem mais do que isso. A disputa parava no meio, e **quem aceitava pagar menos
ficava na liderança**.

## As opções

| Opção | Vantagem | Problema |
|---|---|---|
| Aumentar o limite de rodadas | Uma linha de código | A requisição fica lenta, e o defeito só muda de lugar |
| Continuar as rodadas em segundo plano | Não prende a requisição | Centenas de lances e eventos para um resultado que já se sabe |
| **Calcular onde a disputa termina** | Poucos lances, sempre o líder certo | O histórico não mostra os passos do meio |

## A regra

Não é preciso simular a disputa, porque o fim dela é conhecido: **vence o maior valor máximo, pagando um incremento acima do segundo**. É
a mesma regra do eBay, e tem nome: leilão de segundo preço, ou de Vickrey.

O `ProxyDuel` calcula o próximo lance já no valor final:

- **Quem desafia vai vencer:** dá um lance só, um incremento acima do limite do segundo.
- **O líder vai se defender:** quem desafia vai até o próprio limite, e o líder cobre. São dois lances.
- **Empate:** vence quem definiu o valor primeiro. O desafiante para um incremento antes, para o líder poder responder.

A disputa de 1500 e 2000 agora usa 2 lances automáticos, e termina em 1510.

## Por que isso ficou fácil agora

A regra é uma função do domínio: recebe o leilão e os valores máximos, e devolve o próximo lance. Ela não conhece o banco, o HTTP nem o
relógio. Por isso, o `ProxyDuelTest` pode sortear 20 mil disputas em menos de um segundo e conferir o que precisa valer em todas:

- ninguém paga mais do que o seu máximo;
- a disputa termina em até 3 lances;
- no fim, ninguém de fora consegue cobrir o preço.

Isso se chama **teste baseado em propriedades**. Você descreve a regra, e não os exemplos, e o computador procura o caso que a quebra.
Bibliotecas como o jqwik fazem isso melhor: quando acham um erro, reduzem o caso ao menor possível.

## O que isso custa

- **O histórico fica mais curto.** Quem acompanha vê o preço saltar, e não subir aos poucos.
- **O segundo valor máximo aparece.** O lance de quem perdeu mostra o limite dessa pessoa. O eBay também mostra.
- **O incremento manda mais do que o máximo.** Com 300 e 305 e incremento de 10, quem definiu 300 pode vencer se já estiver liderando
  perto do limite, porque 305 não cobre o mínimo.
- **Um lance pode chegar no meio.** Entre ler o leilão e dar o lance, outra pessoa pode mudar o preço. O leilão recusa, e a requisição
  daquela pessoa continua a disputa.

## Exercício no cluster

Atualize o serviço com `redeploy.sh bid-service`.

1. Crie um leilão com incremento de 10. Com `bidder1`, dê um lance de 110 com máximo de 1500. Com `admin1`, dê um de 120 com máximo de
   2000. Quantos lances aparecem no histórico?
2. Antes de testar, diga quem vence e por quanto se os dois máximos forem iguais. Depois confira.
3. Em `ProxyDuel`, troque `add(auction.increment())` por `add(BigDecimal.ZERO)` e rode `mvn test -Dtest=ProxyDuelTest`. Quais testes
   percebem? Desfaça a troca.
4. No Conduktor, conte os eventos dessa disputa no tópico `bidflow.bid.events`. Quantos seriam de 10 em 10?
