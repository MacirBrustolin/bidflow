# Passo 5.4: Enxergar o cluster

## O problema

A pasta `k8s/monitoring` já instalava o Prometheus e o Grafana, mas nenhum dado do BidFlow chegava lá. E sem nenhum erro: a lista de alvos
só ficava vazia. Eram três defeitos, um atrás do outro:

| Defeito | Por que não funcionava |
| --- | --- |
| O `ServiceMonitor` procurava Services com a etiqueta `app` | A etiqueta estava nos pods. Os Services não tinham nenhuma |
| Ele pedia a porta `"8080"` | O campo é o **nome** da porta, e as portas não tinham nome |
| Quatro serviços respondiam 401 em `/actuator/prometheus` | Só o `notification-service` deixava ler sem token |

Além disso, o Prometheus e o Grafana usavam portas que o Kind não abre para a sua máquina, então não dava para acessá-los.

## Como o Prometheus encontra um pod

O Prometheus **busca** as métricas, em vez de esperar que os serviços as enviem. Para isso, precisa saber onde eles estão:

```text
ServiceMonitor ──(etiqueta)──> Service ──(selector)──> pods
      │                                                  ▲
      └── o Prometheus Operator lê e configura ──> Prometheus ── GET /actuator/prometheus a cada 15 s
```

Agora há **um** `ServiceMonitor` para todos os serviços. Um serviço novo só precisa da etiqueta `bidflow.io/metrics: "true"` e de uma porta
chamada `http`. Cada réplica vira um alvo separado, porque o Prometheus fala com o pod, e não com o Service.

### Quem pode ler as métricas

`/actuator/prometheus` não pede token, porque quem lê é uma máquina, de dentro do cluster. O cuidado é não abrir para fora: o gateway não
tem rota para `/actuator` dos serviços, e o Ingress de `api.local` agora só leva `/api` e `/ws`.

## Quem mede o consumidor travado?

A parte anterior deixou uma pergunta: a *liveness* não percebe que um consumidor do Kafka parou de ler. O número que mostra isso é o
**lag**, a quantidade de mensagens que um grupo ainda não leu.

| Quem mede | Com o consumidor travado |
| --- | --- |
| O próprio consumidor | Ele só atualiza o número quando busca mensagens. Travado, ele não busca, e o último valor bom continua lá |
| **Um processo à parte (`kafka-exporter`)** | Pergunta ao Kafka o fim da partição e onde o grupo está. O número cresce |

A lição vale para qualquer alerta: quem mede não pode ser quem travou. O Strimzi cria o exporter com poucas linhas em
`k8s/kafka/deployment.yaml`.

No teste, uma trava no banco segurou o `notification-service` enquanto 12 lances chegavam. O serviço continuava de pé, e a *liveness*
respondia bem. O lag foi a 12, e o alerta `ConsumidorKafkaAtrasado` disparou depois de um minuto.

### Por que esperar um minuto

O alerta tem `for: 1m`. Um atraso de alguns segundos é normal, e um alerta que dispara à toa deixa de ser lido.

## O que isso custa

- **Memória.** O Prometheus, o Grafana e os pods deles usam mais de 1 GB. Por isso ficam em um script separado do `deploy-all`.
- **Os dados se perdem.** Aqui o Prometheus não tem volume. Se o pod for recriado, o histórico começa do zero.
- **Ninguém recebe o alerta.** Ele aparece no Prometheus. Para virar e-mail ou mensagem, falta configurar o Alertmanager.
- **Média esconde demora.** O painel mostra o tempo médio. Um lance lento entre cem rápidos não aparece. Para isso existem os percentis.

## Exercício no cluster

Acrescente `127.0.0.1 grafana.local` e `127.0.0.1 prometheus.local` ao arquivo hosts. Depois:

```bash
kubectl apply -f k8s/kafka/deployment.yaml
kubectl apply -f k8s/api-gateway/ingress.yaml -n bidflow
./scripts/linux-deploy/redeploy.sh api-gateway auction-service bid-service payment-service notification-service
./k8s/monitoring/deploy.sh        # no Windows: .\k8s\monitoring\deploy.ps1
```

1. Abra http://prometheus.local/targets. Quantos alvos o `bid-service` tem? Rode
   `kubectl scale deployment/bid-service -n bidflow --replicas=3` e olhe de novo.
2. Abra o painel BidFlow em http://grafana.local (`admin` / `prom-operator`) e rode `./scripts/smoke-test.sh` algumas vezes.
3. Trave o `notification-service` por 3 minutos e faça mais de 5 lances. Acompanhe o painel e http://prometheus.local/alerts:

   ```bash
   kubectl exec -n bidflow deployment/postgres -- psql -U keycloak -d notification -c \
     "begin; lock table kafka_processed_messages in access exclusive mode; select pg_sleep(180); commit"
   ```

4. Tire a etiqueta com `kubectl label service bid-service -n bidflow bidflow.io/metrics-`. O alerta `PodSemMetricas` dispara? Por que um
   alvo que some é diferente de um alvo que falha? Coloque a etiqueta de volta com `kubectl apply -f k8s/bid-service/service.yaml`.
5. Desafio: o outbox pode ficar com eventos parados sem ninguém ver. Crie no `auction-service` uma métrica com a quantidade de linhas sem
   `published_at` e um alerta para ela.
