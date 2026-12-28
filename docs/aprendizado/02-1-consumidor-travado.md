# 2.1. O consumidor travado

> Este texto responde ao exercício B do [passo 1](01-base-confiavel.md). Tente resolvê-lo antes.

## O problema

Quando um leilão terminava com vencedor, o `notification-service` parava de avançar na partição daquele leilão. Todos os
avisos seguintes da mesma partição ficavam presos, e nada aparecia na DLT (*dead letter topic*, o tópico para onde vão as
mensagens que não puderam ser processadas).

Uma mensagem que sempre falha e impede as outras de andar é chamada de **poison pill**.

## Por que travava

Eram três erros, um escondendo o outro:

1. **A causa.** O aviso do WebSocket era montado com `Map.of(...)`, que não aceita valores nulos. `AUCTION_ENDED` ainda não
   tem pedido, então `orderId` é nulo.
2. **Uma segunda causa, logo atrás.** Com o e-mail desligado, que é o padrão, o serviço chamava um objeto que não existe.
3. **O que transformava um erro em travamento.** Depois de 5 novas tentativas, a mensagem deveria ir para a DLT. Só que o
   consumidor já a tinha convertido em objeto Java, e o produtor da DLT só sabia gravar bytes. O envio falhava, e o Spring
   recomeçava do zero.

O erro 3 existia também no `auction-service` e no `payment-service`, à espera de uma falha qualquer.

```text
antes:   erro -> 5 novas tentativas -> DLT falha -> lê a mesma mensagem de novo -> erro -> ...
depois:  erro -> 5 novas tentativas -> DLT -> confirma o offset -> próxima mensagem
```

## Por que o pagamento funcionava

O Kafka não entrega a mensagem e a apaga. Ela continua no tópico, e cada grupo de consumidores (`group.id`) guarda a própria
posição, o **offset**. O grupo do `payment-service` avançava normalmente enquanto o do `notification-service` estava parado.

## A escolha: converter o JSON mais tarde

Antes, a conversão de bytes para objeto acontecia dentro do cliente Kafka, antes de o Spring receber a mensagem. Um JSON
inválido também travava a partição, porque o erro surgia cedo demais para ser tratado.

| Opção | A favor | Contra |
|---|---|---|
| `ErrorHandlingDeserializer` e um produtor da DLT que grava objetos | O listener não muda | A DLT recebe o objeto convertido de volta, sem os campos que o serviço não conhece |
| **Ler bytes e converter ao chamar o listener** | A DLT recebe a mensagem original | A assinatura dos listeners muda |

O `BidPlacedEvent` do `auction-service` tem 5 campos, menos do que o evento enviado. Com a primeira opção, uma mensagem na
DLT teria perdido, por exemplo, o título do leilão. Por isso ficou a segunda. Veja `KafkaConsumerConfig` em cada serviço.

## O que isso custa

- **A partição espera durante as tentativas.** São cerca de 5 segundos por mensagem com erro.
- **A ordem muda.** A mensagem que foi para a DLT será tratada depois das seguintes, ou nunca.
- **Uma falha passageira longa também vai para a DLT.** Se o banco ficar fora por mais de 5 segundos, mensagens boas vão
  parar lá.
- **Alguém precisa olhar a DLT.** Ainda não há alerta nem reenvio.

## Como o teste funciona

`KafkaErrorHandlingTest` usa a configuração real do serviço com um Kafka em memória. Ele envia uma mensagem ruim seguida de
uma boa e verifica três coisas: a boa foi processada, a ruim está na DLT e o conteúdo é idêntico ao enviado. Rode o teste
com o código anterior e veja a espera estourar.

## Exercício no cluster

Se o seu cluster ainda tem a versão antiga, com `LAG` maior que zero, atualize os três serviços e veja a fila andar sozinha:

```bash
./scripts/linux-deploy/redeploy.sh notification-service auction-service payment-service

kubectl exec -n kafka kafka-cluster-broker-pool-0 -c kafka -- \
  bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --all-groups
```

Agora envie uma mensagem inválida:

```bash
echo '{isto não é json' | kubectl exec -i -n kafka kafka-cluster-broker-pool-0 -c kafka -- \
  bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic bidflow.bid.events
```

E leia a DLT (`Ctrl+C` para sair):

```bash
kubectl exec -it -n kafka kafka-cluster-broker-pool-0 -c kafka -- \
  bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic bidflow.bid.events.DLT \
  --from-beginning --property print.headers=true
```

1. Você enviou uma mensagem, mas aparecem duas na DLT. Por quê? Procure o cabeçalho `kafka_dlt-original-consumer-group`.
2. A mensagem inválida foi para a DLT na hora, sem as 5 novas tentativas. Por que não adianta tentar de novo?
3. Por que os avisos antigos chegaram depois do redeploy, se os leilões já tinham terminado?
4. Desafio: como você reenviaria uma mensagem da DLT para o tópico original? O que acontece se só um dos dois grupos tinha
   falhado?

A pergunta 4 leva à próxima parte: processar o mesmo evento duas vezes sem repetir o efeito.
