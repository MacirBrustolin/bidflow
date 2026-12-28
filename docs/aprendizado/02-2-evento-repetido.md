# 2.2. O evento repetido

## O problema

O mesmo evento pode chegar duas vezes. Não é um defeito do Kafka: é o preço de não perder eventos. Veja o `OutboxRelay`,
que copia os eventos do banco para o Kafka:

```text
1. lê até 50 linhas pendentes da tabela outbox_messages
2. envia cada uma para o Kafka
3. confirma no banco que todas foram enviadas      <- e se o pod cair entre o 2 e o 3?
```

Se o pod cair ali, as linhas continuam pendentes, e tudo é enviado de novo. A outra ordem, confirmar antes de enviar, perderia
eventos. Por isso quase todo sistema escolhe entre:

| Garantia | O que pode acontecer |
|---|---|
| *at-most-once* | O evento se perde |
| ***at-least-once*** | O evento se repete |

O BidFlow usa a segunda. O consumidor é quem precisa lidar com a repetição, e um consumidor assim é chamado de
**idempotente**: processar duas vezes dá o mesmo resultado que processar uma.

## O que estava errado

Já havia uma proteção, a tabela `kafka_processed_messages`. Ela guardava a posição da mensagem: tópico, partição e offset.
Isso reconhece uma mensagem **lida** duas vezes, mas não um evento **enviado** duas vezes, porque o segundo envio ocupa uma
posição nova:

```text
offset 10: leilão X encerrado   -> posição nova, processa
offset 11: leilão X encerrado   -> posição nova, processa de novo (o vencedor recebe dois avisos)
```

## A escolha: o evento tem identidade

Cada linha do outbox já tem um id, criado uma só vez, na mesma transação que gerou o evento. O relay agora o envia no
cabeçalho `event-id`, e o consumidor guarda esse id.

| Opção | A favor | Contra |
|---|---|---|
| Id no corpo do evento | Fica visível no JSON | Muda o contrato de todos os eventos |
| **Id no cabeçalho** | O corpo não muda, e a DLT preserva o cabeçalho | Quem reenvia à mão precisa copiar o cabeçalho |
| Transações do Kafka (*exactly-once*) | O Kafka cuida da repetição | Só vale de Kafka para Kafka. Aqui o resultado vai para o Postgres |

Mensagens sem o cabeçalho ainda são reconhecidas pela posição. Isso permite atualizar os serviços em qualquer ordem.

## Por que tudo fica na mesma transação

Leia `KafkaConsumerIdempotency.processOnce`. O registro do id e as mudanças feitas pelo handler são confirmados juntos:

- Se o handler falhar, o id não é gravado, e a nova tentativa funciona.
- Se dois pods processarem o mesmo evento ao mesmo tempo, o índice único deixa só um confirmar. O outro desfaz tudo.

## O que isso custa

- **Uma escrita a mais no banco** por evento, em uma tabela que só cresce. Um dia ela precisará de limpeza.
- **O que não está no banco pode se repetir.** O aviso pelo WebSocket sai antes da confirmação, então uma nova tentativa pode
  mostrá-lo duas vezes na tela. O mesmo vale para um e-mail ou uma cobrança em um serviço externo.

## Exercício no cluster

Depois de atualizar os serviços (`redeploy.sh auction-service bid-service payment-service notification-service`), envie o
mesmo evento duas vezes. Os campos são separados por tabulação: cabeçalho, chave e corpo.

```bash
event='event-id:exercicio-1\tchave\t{"eventType":"AUCTION_ENDING_SOON","auctionId":"11111111-1111-1111-1111-111111111111","sellerId":"exercicio","title":"Teste"}\n'

printf "$event$event" | kubectl exec -i -n kafka kafka-cluster-broker-pool-0 -c kafka -- \
  bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic bidflow.auction.events \
  --property parse.headers=true --property parse.key=true
```

E veja o que foi gravado:

```bash
kubectl exec -n bidflow deployment/postgres -- psql -U keycloak -d notification \
  -c "select user_id, title, created_at from user_notifications where user_id = 'exercicio'" \
  -c "select consumer_group, event_id, topic_partition, record_offset from kafka_processed_messages order by processed_at desc limit 3"
```

1. Quantos avisos foram gravados? Troque para `exercicio-2` e envie de novo. O que muda?
2. Volte à pergunta 4 da [parte 1](02-1-consumidor-travado.md). Se só um dos dois grupos falhou, o que acontece agora ao
   reenviar a mensagem da DLT com o mesmo `event-id`?
3. Apague a linha `exercicio-1` de `kafka_processed_messages` e envie o evento outra vez. O que isso diz sobre limpar essa
   tabela?
4. O `payment-service` já não criava dois pagamentos para o mesmo pedido, mesmo antes desta mudança. Procure o motivo em
   `CreatePaymentFromOrderService` e nas migrations. Quando essa outra forma de proteção é suficiente?
