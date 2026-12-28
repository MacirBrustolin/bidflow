# Passo 5.2: O aviso que não chega

## O problema

O `notification-service` lê os eventos do Kafka e avisa o navegador por WebSocket. Com uma réplica, tudo funciona. Com duas, parte das
pessoas deixa de receber avisos, sem nenhum erro no log.

São duas regras corretas que não combinam:

- **No Kafka**, réplicas do mesmo grupo dividem o trabalho: cada evento chega a **uma** réplica.
- **No WebSocket**, a conexão fica aberta com **um** pod, e só ele consegue escrever nela.

```text
Kafka ── evento ──> pod A           Ana está conectada no pod B.
                                    O pod A não encontra a conexão dela e não faz nada.
```

No teste com duas réplicas e a mesma pessoa conectada nas duas, uma recebeu os avisos da venda e a outra não recebeu nenhum.

## As opções

| Opção | Como funciona | Por que sim ou não |
| --- | --- | --- |
| Um grupo do Kafka por réplica | Toda réplica lê todos os eventos | Cada réplica gravaria a notificação no banco, a não ser que o consumo fosse separado em dois. E cada pod novo deixa um grupo para trás |
| Broker STOMP externo (RabbitMQ) | O Spring repassa as assinaturas a ele | É a solução pronta do Spring, mas traz mais um servidor de mensagens |
| **Canal do Redis (pub/sub)** | Quem lê o evento publica no canal, e todas as réplicas ouvem | O Redis já está no cluster, e o código é pequeno |

## A escolha

```text
Kafka ── evento ──> pod A ── grava no banco
                      │
                      └── PUBLISH ──> Redis ──┬──> pod A ──> conexões do pod A
                                              └──> pod B ──> conexões do pod B (Ana)
```

O Kafka continua dividindo o trabalho que deve acontecer **uma vez**, que é gravar a notificação. O Redis espalha o que deve acontecer
**em todo lugar**, que é tentar entregar. Está em `LiveMessageRelay`.

### Pub/sub não é um tópico do Kafka

| | Tópico do Kafka | Canal do Redis |
| --- | --- | --- |
| Guarda a mensagem | Sim | Não |
| Quem estava desligado | Lê depois | Perdeu |
| Serve para | Fatos que não podem se perder | Avisos do momento |

Perder um aviso na tela é aceitável aqui, porque a notificação está no banco e aparece quando a página é carregada de novo.

### Sem o Redis

A réplica que leu o evento entrega às conexões dela, e o resto fica sem o aviso na tela. O erro não sobe para o listener do Kafka: se
subisse, o evento seria repetido e acabaria na DLT, com a notificação junto.

Também foi preciso cuidar da partida. O Spring volta a ouvir o canal quando a conexão **cai**, mas desiste se o Redis já está fora quando
o serviço **inicia**, e o pod não ficaria de pé. Veja `RedisPubSubConfig`.

### A sessão fixa no Ingress

Quando uma rede bloqueia WebSocket, o SockJS troca a conexão por várias requisições HTTP. O pod que abriu a sessão é o único que a conhece,
e o Ingress espalharia as requisições entre os dois. Por isso `/ws` tem um Ingress só dele, com `affinity: cookie`: a primeira resposta
traz um cookie, e as próximas requisições voltam ao mesmo pod.

A sessão fixa **não** resolve o problema do início. Ela mantém a pessoa no mesmo pod, mas não leva o evento até ele.

## O que isso custa

- Toda réplica recebe todas as mensagens, até as de pessoas que não estão nela. Com muitas réplicas, isso pesa.
- O Redis fora por um tempo atrasa o consumo: cada aviso espera até 0,5 s antes de desistir.
- Depois que o Redis volta, uma réplica pode levar até 30 s para ouvir o canal de novo.
- Mais uma réplica usa mais memória no Kind.
- No Docker Compose há uma réplica só. O nginx de lá não fixa a sessão, então o modo HTTP do SockJS não funcionaria com duas.

## Para atualizar um cluster que já existe

O caminho `/ws` mudou de Ingress, então aplique o Ingress antes:

```bash
kubectl apply -f k8s/redis -n bidflow
kubectl apply -f k8s/frontend/ingress.yaml
./scripts/linux-deploy/redeploy.sh notification-service
```

Se o segundo comando reclamar que `/ws` já está definido, rode de novo: o ingress-nginx ainda não tinha visto a primeira mudança.

## Exercício

1. Rode `kubectl exec -it -n bidflow deployment/redis -- redis-cli subscribe notification-service:live` em um terminal e
   `./scripts/smoke-test.sh` em outro. Quais mensagens têm `userId` e quais não têm?
2. Rode `kubectl exec -n bidflow deployment/redis -- redis-cli pubsub numsub notification-service:live`. O que é esse número? Mude as
   réplicas com `kubectl scale` e olhe de novo.
3. Veja o cookie da sessão com `curl -si -X POST http://app.local/ws/000/teste/xhr`.
4. Abra um `kubectl port-forward` para cada pod, um na porta 9001 e outro na 9002, e ouça os dois ao mesmo tempo com
   `WS_URL=http://localhost:9001 ./scripts/ws-listen.sh bidder1 /user/queue/notifications 60`. Pare o Redis com
   `kubectl scale deployment/redis -n bidflow --replicas=0` e faça uma venda. Qual pod avisou? O que isso diz sobre as partições do Kafka?
