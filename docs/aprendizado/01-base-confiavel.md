# 1. Base confiável

## O problema

Para estudar um sistema distribuído, você precisa conseguir quebrá-lo e recriá-lo sem medo. Três coisas atrapalhavam:

- O README mandava rodar `docker compose up`, mas o arquivo não existia. O único caminho era montar um cluster Kubernetes.
- O CI estava vermelho havia meses por causa de um teste de tela desatualizado. Com o CI sempre vermelho, uma falha nova passa despercebida.
- O gateway e o config-server não tinham teste nenhum no CI.

## Conceito 1: "iniciou" não é "está pronto"

Um contêiner em execução pode ainda não aceitar conexões. O gateway, por exemplo, busca as rotas no config-server uma
única vez, ao iniciar. Se ele subir antes, fica no ar sem rota nenhuma e responde 404 para tudo.

Por isso cada serviço do [docker-compose.yml](../../docker-compose.yml) tem um `healthcheck`, e quem depende dele espera:

```yaml
depends_on:
  config-server:
    condition: service_healthy                  # espera ficar saudável
  kafka-init:
    condition: service_completed_successfully   # espera uma tarefa terminar
```

**O que isso custa:** a ordem só é garantida na subida. Se o config-server cair depois, ninguém reinicia sozinho. No
Kubernetes não existe `depends_on`: usam-se `readinessProbe` e novas tentativas dentro da própria aplicação.

## Conceito 2: um broker, dois endereços

Um cliente Kafka se conecta duas vezes. Na primeira, pergunta quem são os brokers. Na segunda, usa o endereço que o
broker respondeu, que é o `advertised.listeners`.

| Quem conecta                  | Endereço         |
|-------------------------------|------------------|
| Outro contêiner               | `kafka:29092`    |
| Sua máquina (IDE, terminal)   | `localhost:9092` |

Se o broker anunciasse só `localhost:9092`, um serviço em contêiner faria a primeira conexão e, na segunda, tentaria
falar com ele mesmo. É um dos erros mais comuns com Kafka em Docker.

## Conceito 3: uma única fonte de configuração

O config-server, os bancos e os usuários do Keycloak estavam escritos dentro de ConfigMaps do Kubernetes, e o Compose
não consegue ler esse formato.

| Opção                                       | Vantagem                          | Desvantagem                                  |
|---------------------------------------------|-----------------------------------|----------------------------------------------|
| Copiar os arquivos para o Compose           | Rápido                            | As cópias divergem com o tempo               |
| Extrair do YAML com um contêiner auxiliar   | Não mexe no Kubernetes            | Difícil de entender depois                   |
| **Arquivos reais + Kustomize** (escolhida)  | Um só lugar para editar           | Um conceito a mais: `kubectl apply -k`       |

Agora os arquivos ficam em `k8s/config-server/config-repo`, `k8s/postgres/init` e `k8s/keycloak/realm`. O Compose monta
essas pastas, e o `kustomization.yaml` gera a partir delas os mesmos ConfigMaps de antes.

## Conceito 4: testar o comportamento, não a aparência

O teste de login procurava o texto `seller1`. A tela mudou para um botão "Seller", e o teste quebrou, embora tudo
funcionasse. O novo teste clica no botão e confere se o formulário foi preenchido, que é o que importa para quem usa.

A mesma ideia vale para o [teste do gateway](../../api-gateway/src/test/java/com/bidflow/apigateway/GatewayRoutingTest.java).
Um servidor falso anota o que recebeu, e o teste confere que a requisição chegou uma única vez e com o token. Uma
requisição repetida em `POST /bids` seria um lance a mais, e a resposta ao cliente não mostraria isso.

O CI também sobe o ambiente inteiro e roda o [smoke-test.sh](../../scripts/smoke-test.sh), que vai do login ao pagamento.
Repare na função `wait_until`: como os serviços conversam por eventos, o pagamento não existe no mesmo instante em que o
leilão termina. Isso é **consistência eventual**, e quem testa ou usa o sistema precisa contar com ela.

## Exercício: encontre um consumidor travado

Suba tudo e rode o smoke test, que termina com sucesso:

```bash
docker compose --profile apps up -d --build --wait
./scripts/smoke-test.sh
```

Agora veja a posição de cada grupo de consumidores:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 --describe --all-groups
```

A coluna `LAG` mostra quantas mensagens ainda não foram processadas.

1. Qual grupo tem `LAG` maior que zero? Rode o smoke test de novo. O número diminui ou aumenta?
2. O que aparece em `docker compose logs notification-service`? Esse erro é a causa ou uma consequência? Siga o código a
   partir de `KafkaNotificationListeners.onAuctionEvent` e tente achar o erro original, que não aparece no log.
3. A mensagem deveria ter ido para o tópico `bidflow.auction.events.DLT` depois de 5 novas tentativas. Ela foi? Por quê?
4. Por que o pagamento funcionou, se os dois serviços leem o mesmo tópico?

Anote suas respostas antes de ir para o passo 2, que corrige esse problema.

<details>
<summary>Dica para a pergunta 2</summary>

O evento é `AUCTION_ENDED`, que ainda não tem pedido. Veja o que `Map.of` faz quando recebe um valor nulo.

</details>

<details>
<summary>Dica para a pergunta 4</summary>

Procure o que é um `group.id`. Cada grupo guarda a própria posição no tópico.

</details>
