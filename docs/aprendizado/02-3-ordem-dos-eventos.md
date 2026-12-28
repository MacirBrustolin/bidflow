# 2.3. A ordem dos eventos

## O problema

Alguns eventos só fazem sentido em ordem: um leilão começa, recebe lances e termina. O Kafka garante a ordem **dentro de uma
partição**, e mensagens com a mesma chave vão para a mesma partição. Por isso o BidFlow usa o id do leilão como chave (nos
pagamentos, o id do pedido).

Só que essa garantia começa quando a mensagem chega ao Kafka. Antes disso, quem cuida da ordem é o nosso `OutboxRelay`, e
ele falhava de três formas:

| Situação | O que acontecia |
|---|---|
| O envio de um evento falha | O relay seguia para o próximo, que passava na frente |
| Dois eventos com o mesmo `created_at` | A ordem entre eles era sorteada |
| Duas réplicas do serviço | As duas liam as mesmas linhas e publicavam ao mesmo tempo |

## As três correções

**1. Se um evento falha, os próximos da mesma chave esperam.** Os de outros leilões continuam. É a mesma ideia das partições:
ordem dentro de um leilão, independência entre leilões.

```text
pendentes:   A1 (falha)   A2   B1
antes:       publica A2 e B1, e depois A1      <- A2 passou na frente
agora:       publica B1, e na próxima rodada A1 e A2
```

**2. A ordem vem de um contador do banco.** A coluna `position` cresce a cada linha gravada. Um relógio pode empatar, e varia
entre máquinas.

**3. Só uma réplica publica por vez.** Antes de ler, o relay tenta pegar uma trava do Postgres:

| Opção | A favor | Contra |
|---|---|---|
| `SELECT ... FOR UPDATE SKIP LOCKED` | As réplicas dividem o trabalho | Uma pode publicar A2 enquanto a outra ainda envia A1 |
| **`pg_try_advisory_xact_lock`** | Uma réplica por vez, e a trava some se o pod cair | As outras réplicas não ajudam a publicar |
| Debezium, que lê o log do banco | Rápido, e sem consultar o banco a cada 2 s | Mais um sistema para operar |

## O que isso custa

- **Um evento com defeito segura os próximos do mesmo leilão** até alguém agir. A métrica `bidflow_outbox_pending` mostra a
  fila crescendo. Se uma única chave acumular 50 pendentes, ela ocupa o lote inteiro e segura as outras também.
- **Publicar não fica mais rápido com mais réplicas.**
- **A ordem é a de gravação, não a de confirmação.** Se dois lances do mesmo leilão forem gravados ao mesmo tempo, o segundo
  pode ser confirmado, e publicado, antes do primeiro. Quem resolve isso é a disputa entre lances, assunto do passo 3.

## Exercício no cluster

Vamos gravar três eventos direto no outbox do `auction-service`. O primeiro tem um JSON inválido:

```bash
kubectl exec -i -n bidflow deployment/postgres -- psql -U keycloak -d auction <<'SQL'
insert into outbox_messages (id, topic, message_key, payload_type, payload, created_at)
select gen_random_uuid(), 'bidflow.auction.events', chave, 'com.bidflow.auction.domain.events.AuctionEvent', corpo, now()
from (values
  (1, 'teste-a', '{com erro'),
  (2, 'teste-a', '{"eventType":"AUCTION_STARTED","auctionId":"11111111-1111-1111-1111-111111111111"}'),
  (3, 'teste-b', '{"eventType":"AUCTION_STARTED","auctionId":"22222222-2222-2222-2222-222222222222"}')
) as v (n, chave, corpo)
order by n;
SQL
```

Espere alguns segundos e veja o que foi publicado:

```bash
kubectl exec -n bidflow deployment/postgres -- psql -U keycloak -d auction \
  -c "select position, message_key, published_at from outbox_messages where message_key like 'teste-%' order by position"
```

1. Qual linha foi publicada? Por que a segunda não foi, se o conteúdo dela está certo?
2. Veja o erro em `kubectl logs -n bidflow deployment/auction-service --tail=20`. De quanto em quanto tempo ele se repete?
3. Conserte o primeiro evento e consulte de novo. Compare os `published_at` das três linhas:

   ```bash
   kubectl exec -n bidflow deployment/postgres -- psql -U keycloak -d auction \
     -c "update outbox_messages set payload = '{\"eventType\":\"AUCTION_CREATED\",\"auctionId\":\"11111111-1111-1111-1111-111111111111\"}' where payload = '{com erro'"
   ```

4. O consumidor, na [parte 1](02-1-consumidor-travado.md), faz o contrário: desiste da mensagem com erro e segue em frente.
   Por que faz sentido o produtor esperar e o consumidor não?
