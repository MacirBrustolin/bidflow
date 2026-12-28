# 2.4. Seguir uma requisição

## O problema

Um clique em "Encerrar leilão" passa pelo gateway, pelo `auction-service`, pelo Kafka e chega ao `payment-service` e ao
`notification-service`. Se o aviso não aparecer, em qual deles está o erro? Cada um tem o próprio log, com linhas de todos os
usuários misturadas.

A solução é um **id de correlação**: o gateway cria um número por requisição (`X-Correlation-Id`), e todos os serviços o
escrevem em cada linha de log. O BidFlow já tentava fazer isso, mas o id se perdia logo no primeiro serviço.

## Por que o id se perdia

Dentro de um serviço, o id fica no **MDC**, um espaço de contexto do log que pertence à *thread*. O código lia o MDC na hora
de publicar no Kafka. Só que quem publica é o relay do outbox, uma tarefa agendada que roda em outra thread, segundos
depois:

```text
thread da requisição:   id no MDC -> grava no outbox -> responde -> limpa o MDC
thread do relay:        MDC vazio -> publica sem id
```

O id também não era repassado nas chamadas REST entre serviços, e dois dos três consumidores não o liam.

## A correção

A regra é simples: **o contexto precisa viajar junto com o dado**. Quando o trabalho muda de thread ou de processo, ele não
vai sozinho.

| Salto | Como o id atravessa |
|---|---|
| Requisição para o outbox | Coluna `correlation_id`, gravada com o evento |
| Outbox para o Kafka | Cabeçalho da mensagem, ao lado do `event-id` |
| Kafka para o consumidor | `CorrelationRecordInterceptor` lê o cabeçalho e o põe no MDC |
| REST entre serviços | `CorrelationClientInterceptor` repassa o cabeçalho |

Não confunda os dois ids: o `event-id` é único por evento e serve para reconhecer uma repetição. O de correlação é o mesmo em
todos os eventos nascidos de uma requisição e serve para investigar.

## O que isso custa

- **É feito à mão.** Quem criar um cliente REST ou uma tarefa em outra thread precisa lembrar de repassar o id.
- **Mostra o caminho, mas não o tempo.** Você vê por onde a requisição passou, e não quanto cada parte demorou.
- **O valor pode vir de fora.** O cliente pode enviar o próprio `X-Correlation-Id`. Nunca o use para decidir algo, só para ler
  logs.

A alternativa pronta é o **OpenTelemetry**, que faz esse repasse sozinho e mede cada trecho, com uma ferramenta como o Jaeger
para visualizar. É um bom próximo passo. Fazer à mão primeiro ajuda a entender o que ele faz por baixo.

## Exercício no cluster

Atualize os quatro serviços com `redeploy.sh auction-service bid-service payment-service notification-service`. Depois, rode o
smoke test com um id escolhido por você e procure esse id em todos os serviços:

```bash
CORRELATION_ID=meu-teste ./scripts/smoke-test.sh

kubectl logs -n bidflow -l 'app in (auction-service,bid-service,payment-service,notification-service)' \
  --prefix --tail=-1 | grep meu-teste
```

1. O smoke test usa o mesmo id em todas as requisições. Qual serviço publicou cada evento, e quais o receberam?
2. No navegador, abra as ferramentas de desenvolvedor, encerre um leilão e copie o `X-Correlation-Id` da resposta. Procure-o
   nos logs. O que muda em relação ao smoke test?
3. Um leilão com data marcada é encerrado por uma tarefa agendada, sem requisição. Qual id os eventos dele recebem? Veja
   `OutboxService.currentCorrelationId`.
4. Comente a linha `MDC.remove` do `CorrelationRecordInterceptor` e pense: por que os logs passariam a mentir?
