# 4.2. A saga do lance

## O problema

Um lance muda dois bancos: o preço fica no `auction-service`, e o lance fica no `bid-service`. Era assim:

```text
BEGIN (banco do bid-service)
  pede ao leilão que aceite o lance      <- o preço muda no outro banco, na hora
  grava o lance e o evento
COMMIT
```

O `COMMIT` só protege um dos bancos. Se o `bid-service` caísse depois do aceite, ou se a resposta se perdesse na rede, o leilão
ficava com um **preço fantasma**: um valor com líder, mas sem nenhum lance registrado. E ninguém percebia nem corrigia.

É parecido com o pagamento do texto [3.3](03-3-pagamento-uma-vez.md). A diferença é que agora os dois lados são nossos.

## As opções

| Opção | Como resolve | Problema aqui |
|---|---|---|
| Transação distribuída (2PC) | Os dois bancos confirmam juntos | Se um serviço para, ele prende o outro |
| Desfazer o aceite se algo falhar | Uma chamada "cancele o lance" | Outros lances já podem ter coberto aquele, e o cancelamento também pode falhar |
| **Gravar a intenção antes e insistir até o fim** | O lance nasce pendente e uma tarefa o termina | A resposta pode demorar |

## A saga

**Saga** é uma operação dividida em transações locais, uma por serviço, com um plano para quando uma delas falha.

```text
1. bid-service       grava o lance como PENDING
2. auction-service   aceita: muda o preço e anota o id do lance, na mesma transação
3. bid-service       grava ACCEPTED e o evento, ou REJECTED
```

O plano para falhas é um só: **perguntar de novo**. A cada 5 segundos, o `PendingBidScheduler` procura lances pendentes há mais de 10
segundos e repete a partir do passo 2. Em qualquer ponto que o serviço caia, o lance continua no banco para ser retomado.

Isso só funciona porque repetir é seguro dos dois lados:

- **No leilão**, a tabela `accepted_bids` guarda os lances aceitos. Um id repetido recebe a mesma resposta, mesmo que o preço já
  tenha subido ou o leilão tenha terminado.
- **No `bid-service`**, o resultado só é gravado se o lance ainda estiver `PENDING`. Duas réplicas podem tentar juntas, e só uma
  publica o evento.

Existem sagas que voltam atrás, com **compensação**: um passo que desfaz o anterior, como estornar um pagamento. Aqui não foi
preciso, porque o único passo que pode ser recusado é o do leilão, e ele vem antes de qualquer efeito que alguém veja.

## Três respostas, e não duas

| O leilão... | O lance fica | O cliente recebe |
|---|---|---|
| aceitou | `ACCEPTED` | 201 |
| recusou | `REJECTED` | 409, com o motivo |
| **não respondeu** | `PENDING` | 202, "recebi, mas ainda não terminei" |

O adaptador traduz isso para o núcleo: recusa é um valor (`AuctionAnswer.Refused`), e falta de resposta é uma exceção
(`AuctionUnavailableException`). Ele também ganhou um limite de 2 segundos. Sem isso, o gateway desistiria primeiro, com 5 segundos, e
o usuário veria um erro sem saber do lance.

## A ordem da atualização

O `bid-service` novo depende de o leilão reconhecer o id. Por isso, atualize **primeiro quem recebe, depois quem envia**. O id é
opcional no `auction-service` porque, entre as duas atualizações, o `bid-service` antigo ainda não o envia.

### Toda chamada precisa de um tempo limite

Sem ele, a saga nunca chega a "não sei": a thread só espera. O `bid-service` limitava as chamadas ao `auction-service`, mas não a que
pede o próprio token ao Keycloak. Com o Keycloak travado, o lance esperaria para sempre. Agora as duas usam a mesma configuração, em
`HttpTimeoutConfig`.

## O que isso custa

- **Consistência eventual.** Por alguns segundos, o preço pode já ter mudado e o lance ainda não aparecer no histórico.
- **Um lance pode ser aceito mais tarde.** Se o pedido nem chegou ao leilão, a tarefa o envia quando ele voltar. O prazo e o mínimo
  continuam valendo, mas o usuário pode já ter mudado de ideia.
- **O leilão pode terminar com um lance pendente.** O vencedor é o certo, mas o pedido fica sem o id do lance e o nome dele.
- **A tarefa insiste para sempre.** Um sistema real teria um alerta para lances pendentes há muito tempo. Fica para o passo 5.
- **A disputa automática ainda para depois de 25 rodadas**, com uma chamada HTTP em cada uma. É a próxima parte.

## Exercício no cluster

Atualize com `redeploy.sh auction-service` e depois `redeploy.sh bid-service`.

1. Crie e inicie um leilão pelo site. Depois, faça outra transação segurar a linha dele, para o aceite ficar esperando:

   ```bash
   kubectl exec -it -n bidflow deployment/postgres -- psql -U keycloak -d auction \
     -c "begin; select 1 from auctions where id = 'ID' for update; select pg_sleep(30); commit"
   ```

   Enquanto isso, dê um lance. O que o site mostra? Acompanhe com `kubectl logs -f -n bidflow deployment/bid-service`.
2. No banco `bid`, veja `select amount, status, rejection_reason from bids order by placed_at desc limit 5;`. No banco `auction`, veja
   `accepted_bids`. Quantas linhas o lance tem, depois de tantas tentativas?
3. Imite um serviço que caiu antes do passo 3: volte um lance já superado para pendente com
   `update bids set status = 'PENDING' where id = 'ID';`. Ele termina aceito ou recusado? O preço muda?
4. Repita o exercício 1 e, com o lance pendente, apague o pod: `kubectl delete pod -n bidflow -l app=bid-service`. Quem termina o
   lance?
5. O exercício 3 publicou o evento do lance outra vez, com outro id. O consumidor idempotente do texto
   [2.2](02-2-evento-repetido.md) reconhece essa repetição? Por que na saga de verdade isso não acontece?
