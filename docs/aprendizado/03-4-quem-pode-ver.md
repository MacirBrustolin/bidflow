# 3.4. Quem pode ver o quê

## O problema

Estar logado (**autenticação**) não é o mesmo que poder fazer algo (**autorização**). O BidFlow conferia a primeira e esquecia a
segunda em três lugares:

| Onde | O que acontecia |
|---|---|
| `GET /orders/{id}` | Qualquer usuário logado abria o pedido de qualquer outro, se soubesse o id |
| WebSocket | Qualquer usuário assinava os avisos de outro, e também podia publicar mensagens falsas em um leilão |
| Evento de lance | O e-mail de quem deu o lance ia para o Kafka, e de lá para a tela de todos que acompanhavam o leilão |

O primeiro caso é tão comum que tem nome: **IDOR**, ou *broken object level authorization*, o item número 1 da lista de riscos de
APIs da OWASP.

## Pedido: a regra fica perto do dado

`hasRole('BIDDER')` não resolve, porque todos os compradores têm o mesmo papel. A pergunta é sobre **aquele** pedido: o token é do
comprador, do vendedor ou de um administrador? Por isso a regra está no serviço, depois de carregar o pedido, e não em uma anotação
no controller.

O id é aleatório e difícil de adivinhar, mas isso não é proteção. Ids aparecem em eventos, logs e endereços copiados.

A resposta é 403, como no `payment-service`. Muitos sistemas preferem 404, para nem confirmar que o pedido existe.

## WebSocket: a conexão abre uma vez, mas as mensagens são muitas

As regras HTTP valem quando a conexão abre. Depois disso, o cliente envia comandos STOMP por ela, e o Spring não confere nenhum
sozinho. O `JwtStompChannelInterceptor` só olhava o `CONNECT`. Agora ele confere tudo:

- **Assinar:** só o tópico de um leilão ou os próprios avisos. É uma lista do que pode, então um destino novo nasce fechado. O id do
  leilão é conferido por inteiro, porque o broker aceita curingas: `/topic/**` receberia tudo.
- **Publicar:** ninguém. Só o servidor publica.

O endereço dos avisos também mudou. Antes o cliente dizia de quem eram:

```text
antes    /topic/users.ID-DE-QUALQUER-PESSOA
agora    /user/queue/notifications            o Spring descobre o usuário pelo token da conexão
```

Quando o servidor já sabe quem é o usuário, não pergunte ao cliente.

## Evento: o que você publica, todo mundo lê

Ninguém usava o e-mail do evento de lance. Ele estava ali "por via das dúvidas", e a tela recebia o evento inteiro. Um evento é um
contrato público: qualquer serviço pode passar a lê-lo, e o Kafka o guarda por dias. Leve o id da pessoa, e deixe quem precisa do
e-mail buscá-lo na fonte.

## O que isso custa

- **Cada rota nova precisa da pergunta.** Nada no framework avisa que faltou a regra. O teste que tenta com o usuário errado é a
  defesa.
- **A conexão vive mais que o token.** O token vence em 5 minutos, mas a conexão aberta continua valendo. Fechar no vencimento
  exige guardar a hora e reconectar no site.
- **Os eventos antigos continuam no Kafka**, com o e-mail, até a retenção do tópico apagá-los.

## Exercício no cluster

Atualize os serviços com `redeploy.sh auction-service bid-service notification-service`.

1. Rode `./scripts/ws-listen.sh bidder1 /user/queue/notifications 60` em um terminal e `./scripts/smoke-test.sh` em outro. Quais
   avisos chegam, e em que ordem?
2. Troque o destino por `'/topic/**'`. O que o servidor faz? Procure o motivo nos logs do `notification-service`.
3. Pegue o id do usuário `seller1` em http://keycloak.local. Você consegue receber os avisos dele com o usuário `bidder1`?
4. O site ainda não assina `/user/queue/notifications`: a página de avisos busca pela API. O que mudaria em
   `live-events.service.ts` para o aviso aparecer na hora?
5. Procure os eventos antigos com e-mail no Conduktor, no tópico `bidflow.bid.events`. O arquivo `k8s/kafka/topics.yaml` não define
   por quanto tempo eles ficam, então vale o padrão do Kafka: 7 dias. Como você diminuiria esse prazo só para esse tópico?
