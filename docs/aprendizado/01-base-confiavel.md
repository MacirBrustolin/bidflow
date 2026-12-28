# 1. Base confiável

## O problema

Para estudar um sistema distribuído, você precisa conseguir quebrá-lo e recriá-lo sem medo. Isso não era possível:

- Um deploy do zero no Kind não terminava mais, porque uma dependência mudou de versão sozinha (conceito 1).
- Quando o pod do Postgres era recriado, todos os dados sumiam (conceito 3).
- O CI estava vermelho havia meses e não testava o deploy. Com o CI sempre vermelho, uma falha nova passa despercebida.

## O caminho de uma requisição no cluster

```text
navegador
   |  http://app.local  (o arquivo hosts aponta para 127.0.0.1)
   v
porta 80 da sua máquina -> porta 80 do nó do Kind   (extraPortMappings em k8s/kind/config.yaml)
   v
ingress-nginx     escolhe o Service pelo host e pelo caminho   (k8s/frontend/ingress.yaml)
   v
Service           nome e IP fixos, repassa só para pods prontos   (k8s/frontend/service.yaml)
   v
Pod               o contêiner, que pode ser recriado a qualquer momento
```

O nó do Kind é um contêiner Docker. Por isso as imagens da sua máquina precisam ser copiadas para dentro dele com
`kind load docker-image`.

## Conceito 1: fixar versões

O script instalava o Strimzi, o operador que cuida do Kafka, pelo endereço `install/latest`. Cada versão do Strimzi só
aceita algumas versões do Kafka:

| Strimzi | Versões do Kafka aceitas     | Aceita a nossa, 4.1.2? |
|---------|------------------------------|------------------------|
| 1.0.0   | 4.1.0, 4.1.1, 4.1.2, 4.2.0   | Sim                    |
| 1.1.0   | 4.2.0, 4.2.1, 4.3.0          | Não                    |

Sem ninguém mudar uma linha do projeto, o deploy deixou de funcionar. Agora a versão está fixa em
[k8s/kafka/operator](../../k8s/kafka/operator/kustomization.yaml).

A versão do Kubernetes tinha o mesmo problema: sem uma imagem fixa, ela muda conforme a versão do Kind instalada na sua
máquina. Agora está em `k8s/kind/config.yaml`.

**O que isso custa:** atualizar vira uma tarefa sua, feita de propósito e com teste, em vez de uma surpresa.

**O que é um operador?** Um programa que roda no cluster e entende um tipo novo de recurso. Você declara "quero um Kafka
com 3 brokers" em `k8s/kafka/deployment.yaml`, e o Strimzi cria os pods, volumes e certificados.

## Conceito 2: "iniciou" não é "está pronto"

Um pod em execução pode ainda não aceitar conexões. O gateway, por exemplo, consulta o Keycloak e o config-server ao
iniciar. O Keycloak não tinha `readinessProbe`, então o Kubernetes o considerava pronto assim que o processo começava.

```yaml
readinessProbe:
  httpGet:
    path: /realms/bidflow   # só responde depois que o realm foi importado
    port: 8080
```

| Probe            | Pergunta                 | Se falhar                                   |
|------------------|--------------------------|---------------------------------------------|
| `readinessProbe` | Pode receber tráfego?    | O pod sai do Service, mas continua rodando  |
| `livenessProbe`  | Ainda está funcionando?  | O contêiner é reiniciado                    |

O deploy deste projeto mostrou mais um caso no CI: todos os pods estavam prontos, mas o ingress respondia `503`, porque
ainda não tinha carregado a rota nova. Por isso o script termina testando o endereço de fora, como o seu navegador faz.

## Conceito 3: pods são descartáveis, volumes não

O disco de um contêiner some com ele. O Kafka já guardava os dados em volumes, mas o Postgres não. Se só o banco volta
vazio, os dois lados discordam: o Kafka se lembra de eventos sobre leilões que não existem mais.

O [PersistentVolumeClaim](../../k8s/postgres/pvc.yaml) pede um disco ao cluster, e o Deployment o monta na pasta de dados.
A estratégia `Recreate` desliga o pod antigo antes de criar o novo, porque dois Postgres não podem usar a mesma pasta.

**Outra opção:** o `StatefulSet` cria um volume para cada réplica e é o recurso indicado para bancos com várias réplicas.
Com uma só, o Deployment com volume resolve e tem menos conceitos novos.

## Conceito 4: uma única fonte de configuração

As configurações estavam escritas dentro de ConfigMaps. Agora são arquivos reais em `k8s/config-server/config-repo`,
`k8s/postgres/init` e `k8s/keycloak/realm`. O Kustomize, que já vem no `kubectl apply -k`, gera os ConfigMaps a partir
deles, e o Docker Compose usa os mesmos arquivos. A alternativa era manter cópias, que divergem com o tempo.

## Conceito 5: testar o comportamento

O teste de login procurava o texto `seller1`. A tela mudou para um botão "Seller", e o teste quebrou, embora tudo
funcionasse. O novo teste clica no botão e confere se o formulário foi preenchido.

O CI agora cria um cluster Kind do zero, roda o mesmo script de deploy que você usa e executa o
[smoke-test.sh](../../scripts/smoke-test.sh), do login ao pagamento. Repare na função `wait_until`: como os serviços
conversam por eventos, o pagamento não existe no instante em que o leilão termina. Isso é **consistência eventual**.

## Um aviso sobre o ingress-nginx

O projeto ingress-nginx foi [aposentado em março de 2026](https://www.kubernetes.io/blog/2025/11/11/ingress-nginx-retirement/)
e não recebe mais correções. Para estudo local ele ainda serve, e a versão está fixa. O substituto indicado pelo
Kubernetes é o Gateway API, um bom tema para um passo futuro.

## Exercícios

### A. Destrua um pod e veja o cluster se recuperar

```bash
kubectl get pods -n bidflow --watch                 # deixe aberto em um terminal
kubectl delete pod -n bidflow -l app=postgres       # rode em outro
```

1. Quem criou o pod novo? Dica: `kubectl get replicaset -n bidflow`.
2. Seus leilões continuam em http://app.local? O que teria acontecido sem o volume?
3. Durante a troca, o que o `kubectl get endpointslices -n bidflow` mostra para o Service `postgres`?

### B. Encontre um consumidor Kafka travado

> O problema deste exercício foi corrigido no [passo 2](02-1-consumidor-travado.md). Para vê-lo acontecer, volte ao código
> anterior com `git switch --detach 632db61` e rode `redeploy.sh notification-service` (ou `redeploy.ps1`).

Rode `./scripts/smoke-test.sh`, ou faça o mesmo pela tela: crie um leilão, dê um lance e encerre. Tudo parece funcionar.
Agora veja a posição de cada grupo de consumidores:

```bash
kubectl exec -n kafka kafka-cluster-broker-pool-0 -- \
  bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --all-groups
```

A coluna `LAG` mostra quantas mensagens ainda não foram processadas.

1. Qual grupo tem `LAG` maior que zero? Repita o fluxo. O número diminui ou aumenta?
2. O que aparece em `kubectl logs -n bidflow deployment/notification-service`? Esse erro é a causa ou uma consequência?
   Siga o código a partir de `KafkaNotificationListeners.onAuctionEvent` e tente achar o erro original, que não aparece
   no log.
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
