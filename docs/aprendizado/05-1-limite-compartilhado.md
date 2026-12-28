# 5.1. Um limite para todas as réplicas

## O problema

Cada pessoa pode dar 30 lances por minuto. O `bid-service` contava os lances em um mapa na memória, e isso funcionava com um pod. Com
dois, cada um tem a sua memória:

```text
             ┌→ pod A: "ana deu 20 lances"  → pode
40 lances ───┤
             └→ pod B: "ana deu 20 lances"  → pode
```

Medi com 40 lances divididos entre duas réplicas:

| | Aceitos | Recusados |
|---|---|---|
| Contagem na memória | 40 | 0 |
| Contagem no Redis | 30 | 10 |

A regra é geral: **o que um pod guarda na memória, os outros não veem, e some quando ele reinicia**. Um serviço que não guarda nada de
importante na memória se chama *stateless*, e é isso que permite mudar `replicas: 1` para `replicas: 2` sem medo.

## As opções

| Opção | Vantagem | Problema |
|---|---|---|
| Dividir o limite: 15 por pod | Nada novo para instalar | O Service não divide os lances por igual, e o número de pods muda |
| Mandar cada pessoa sempre para o mesmo pod | O código não muda | O pod reinicia e a conta zera |
| Contar no Postgres | Já existe | Uma escrita em disco por lance, para um dado que vale um minuto |
| **Contar no Redis** | Rápido, em memória, e apaga sozinho | Mais uma peça que pode cair |

## Janela deslizante

O jeito mais simples é um contador que zera a cada minuto. Ele tem um furo: 30 lances às 12:00:59 e mais 30 às 12:01:00 passam, e são
60 em dois segundos.

A janela deslizante olha sempre para os últimos 60 segundos. Ela usa um **conjunto ordenado** do Redis, com um item por lance e a hora
como pontuação:

```text
1. apaga os itens com mais de 60 segundos
2. conta os que sobraram
3. se há menos de 30, adiciona este lance
```

Entre os passos 2 e 3, outra réplica poderia contar também, e as duas aceitariam o lance número 30. É a atualização perdida do texto
[3.2](03-2-lances-simultaneos.md) outra vez. Lá, a solução foi uma trava. Aqui, os três passos vão em um **script Lua**, que o Redis
executa inteiro antes de atender qualquer outro comando.

A hora também vem do Redis, porque os relógios de dois pods podem ser diferentes.

## E se o Redis cair?

| Escolha | Resultado |
|---|---|
| Recusar os lances (*fail closed*) | O leilão para por causa de um contador |
| **Aceitar sem limite (*fail open*)** | Por um tempo, alguém pode exagerar |

Escolhi a segunda, porque o limite evita abuso, mas não decide quem vence. Em um limite de tentativas de senha, a escolha seria a
outra.

Há uma armadilha aqui. O Spring inclui o Redis em `/actuator/health` sozinho, e o Kubernetes usa esse endereço na *liveness probe*. Uma
queda do Redis faria o Kubernetes reiniciar **todos** os pods do `bid-service`, sem resolver nada. Por isso, o Redis ficou de fora da
verificação. A *liveness* deve responder só a uma pergunta: reiniciar este pod ajudaria?

## O que isso custa

- **Mais uma chamada de rede por lance.** Ela costuma levar menos de um milissegundo. Com o Redis fora do ar, cada lance espera até
  meio segundo.
- **Um item por lance na memória.** Com 30 por pessoa não pesa. Para limites de milhares, há algoritmos que guardam só dois números,
  como o *token bucket*.
- **Um Redis só.** Se ele reiniciar, a contagem recomeça do zero. Para este dado, é aceitável.
- **O Postgres e o Kafka continuam na verificação de saúde.** Eles podem causar o mesmo problema de reinício. A separação entre
  *readiness* e *liveness* fica para uma próxima parte.

## Exercício no cluster

Crie o Redis e atualize o serviço. O `redeploy.sh` agora aplica também os manifestos, e por isso cria a segunda réplica:

```bash
kubectl apply -f k8s/redis -n bidflow
./scripts/linux-deploy/redeploy.sh bid-service
```

1. Rode `kubectl get pods -n bidflow -l app=bid-service -o wide`. Depois rode o smoke test e descubra qual pod atendeu o lance:
   `kubectl logs -n bidflow -l app=bid-service --prefix --tail=20`.
2. Veja a contagem de uma pessoa logo depois de dar alguns lances:

   ```bash
   kubectl exec -n bidflow deployment/redis -- redis-cli --scan
   kubectl exec -n bidflow deployment/redis -- redis-cli zrange CHAVE 0 -1 withscores
   kubectl exec -n bidflow deployment/redis -- redis-cli pttl CHAVE
   ```

3. Desligue o Redis com `kubectl scale deployment/redis -n bidflow --replicas=0` e dê um lance. O que aparece nos logs? Os pods
   reiniciam? Ligue de novo com `--replicas=1`.
4. Rode `kubectl scale deployment/bid-service -n bidflow --replicas=3`. O que mudou no limite? E o que acontece com esse número no
   próximo `redeploy.sh`?
5. Duas réplicas também publicam eventos da outbox e recuperam lances pendentes. Por que isso não gera eventos repetidos? As respostas
   estão nos textos [2.3](02-3-ordem-dos-eventos.md) e [4.2](04-2-saga-do-lance.md).
