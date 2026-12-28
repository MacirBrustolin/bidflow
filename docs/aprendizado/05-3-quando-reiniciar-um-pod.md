# Passo 5.3: Quando reiniciar um pod

## O problema

Todos os serviços usavam o mesmo endereço, `/actuator/health`, na *readiness* e na *liveness*. Esse endereço junta tudo que o serviço
usa, inclusive o banco. Se o Postgres parasse por mais de 30 segundos:

```text
Postgres para ─> /actuator/health falha ─> a liveness falha 3 vezes ─> o Kubernetes reinicia os pods de 4 serviços
                                                                              │
              o serviço não inicia sem o banco <─ o contêiner recomeça <──────┘
```

Reiniciar não traz o banco de volta. Só piora: as conexões abertas e o trabalho em andamento se perdem, e cada nova falha faz o
Kubernetes esperar mais antes de tentar de novo, até 5 minutos. O Postgres volta, e os serviços ainda ficam fora por um tempo.

O primeiro commit do PR tem só a verificação no CI, para você ver essa falha acontecer no Kind.

## Três perguntas diferentes

| Probe | Pergunta | Se falhar | O que olha aqui |
| --- | --- | --- | --- |
| `startupProbe` | Já terminou de iniciar? | Depois de 5 minutos, reinicia | O processo |
| `readinessProbe` | Pode receber requisições agora? | Sai do Service, sem reiniciar | O processo e o banco |
| `livenessProbe` | Reiniciar resolveria? | Reinicia o contêiner | Só o processo |

O Spring já separa os endereços: `/actuator/health/liveness` e `/actuator/health/readiness`. No Docker Compose, com o Postgres parado, o
primeiro continuou respondendo 200, e o segundo parou de responder nos quatro serviços que usam banco.

### Por que uma startupProbe

Antes, a espera era um palpite: `initialDelaySeconds: 45`. Em um computador lento, o serviço podia ser reiniciado antes de terminar de
iniciar. Em um rápido, esperava à toa. Com a `startupProbe`, as outras duas só começam quando o serviço inicia.

## O banco deve entrar na readiness?

| Opção | Com o Postgres parado |
| --- | --- |
| Só o processo | Os pods continuam no Service, e cada requisição espera a conexão com o banco até dar erro |
| **Processo e banco** | Os pods saem do Service, e o erro vem na hora |

Escolhi a segunda, porque nenhum desses serviços faz algo útil sem o banco. Ela também protege uma atualização: se a versão nova não
consegue usar o banco, ela nunca fica pronta, e o Kubernetes mantém a antiga.

O cuidado é não colocar na readiness algo de que o serviço pode abrir mão. O Redis fica de fora, porque o lance funciona sem ele. Outro
serviço também fica: se A espera por B, e B por A, nenhum dos dois fica pronto.

## O que isso custa

- **Uma dependência comum tira todas as réplicas ao mesmo tempo.** Ter duas réplicas não ajuda se as duas precisam do mesmo Postgres.
- **A liveness ficou mais simples, e por isso vê menos.** Ela percebe que o serviço parou de responder, mas não que um consumidor do
  Kafka parou de ler. Para isso servem as métricas, na próxima parte.
- **O Postgres e o Keycloak não têm liveness.** Reiniciar um banco sozinho é arriscado, então aqui a decisão fica com você.

## Exercício no cluster

Atualize os serviços:

```bash
./scripts/linux-deploy/redeploy.sh config-server api-gateway auction-service bid-service payment-service notification-service
```

1. Deixe `kubectl get pods -n bidflow -w` aberto e pare o banco com `kubectl scale deployment/postgres -n bidflow --replicas=0`. O que muda
   nas colunas `READY` e `RESTARTS`?
2. Com o banco parado, rode `kubectl get endpointslices -n bidflow -l kubernetes.io/service-name=auction-service -o yaml`. O pod ainda
   está na lista? Qual campo mudou?
3. Volte o banco com `--replicas=1`. Quanto tempo leva para tudo ficar pronto?
4. Troque o caminho da `livenessProbe` do `auction-service` para `/actuator/health`, aplique e repita. Depois rode
   `kubectl describe pod -n bidflow -l app=auction-service` e leia os eventos.
