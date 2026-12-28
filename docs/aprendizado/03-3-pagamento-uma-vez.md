# 3.3. Cobrar uma vez só

## O problema

Confirmar um pagamento envolve o banco do `payment-service` e o gateway de pagamento, que é de outra empresa. O código fazia tudo
em uma transação:

```text
BEGIN
  marca PROCESSING
  cobra no gateway        <- fora do banco, não volta atrás
  marca o resultado e grava o evento
COMMIT
```

Isso causava dois defeitos:

- **Cobrança em dobro.** Ninguém vê o `PROCESSING` antes do `COMMIT`. Dois cliques rápidos encontravam o pagamento livre, e os dois
  cobravam.
- **Recusa que some.** Na recusa, o código gravava `FAILED` e o evento `PAYMENT_FAILED`, e depois lançava uma exceção. A exceção
  desfazia a transação, com a recusa e o evento junto. O `PAYMENT_FAILED` nunca chegou ao Kafka.

A trava do texto anterior sozinha não serve bem aqui: ela ficaria presa durante a chamada ao gateway, que pode levar segundos.

## A correção: duas transações

```text
transação 1   tranca a linha, confere, marca PROCESSING        <- a reserva, visível para todos
              cobra no gateway, sem transação aberta
transação 2   tranca a linha, grava o resultado e o evento
              só agora avisa o usuário da recusa
```

O segundo clique encontra `PROCESSING` e recebe um 409. O caso de uso decide onde cada transação começa pela porta
`TransactionPort`, então continua sem conhecer o Spring. Repare que o `payment-service` já é hexagonal. No passo 4, o
`bid-service` vai ficar assim.

## Sem resposta não é recusa

E se o serviço cair depois de cobrar, ou se o gateway demorar demais? Nós não sabemos se a cobrança aconteceu.

| O que fazer | Risco |
|---|---|
| Tratar como recusa | O cliente paga e o pedido fica em aberto |
| Cobrar de novo | O cliente paga duas vezes |
| **Repetir com a mesma chave de idempotência** | Nenhum, se o gateway reconhecer a chave |

A chave é o id do pagamento mais o número da tentativa. Ela segue duas regras:

- **Sem resposta:** o pagamento continua em `PROCESSING`. Depois de 1 minuto dá para confirmar de novo, com a **mesma** chave. Se já
  tinha cobrado, o gateway só devolve o resultado.
- **Recusa:** é uma resposta. A próxima tentativa é outra cobrança, com chave **nova**. Com a antiga, o gateway repetiria a recusa.

## O que isso custa

- **Depende do gateway.** Stripe, Adyen e outros aceitam essa chave. Sem isso, é preciso consultar o gateway antes de repetir.
- **Um pagamento pode ficar parado.** Se o serviço cair no meio e o cliente não voltar, ninguém repete. Sistemas reais têm uma
  tarefa de **conciliação**, que procura pagamentos parados e pergunta ao gateway o que houve.
- **O pedido recusado continua em aberto.** O `auction-service` recebe `PAYMENT_FAILED` e não faz nada, e o comprador pode tentar de
  novo. Cancelar o pedido depois de um prazo seria um próximo passo.

## Exercício no cluster

Atualize o serviço com `redeploy.sh payment-service` e ligue as recusas do gateway falso, que valem para valores terminados em
`,99`:

```bash
kubectl set env -n bidflow deployment/payment-service BIDFLOW_PAYMENT_STUB_SIMULATE_FAILURES=true
```

1. Venda um item por 150.99 e tente pagar com `bidder1`. No Conduktor (http://conduktor.local), procure o `PAYMENT_FAILED` no tópico
   `bidflow.payment.events`.
2. Entre no banco com `kubectl exec -it -n bidflow deployment/postgres -- psql -U keycloak -d payment` e veja a tentativa:
   `select status, attempt, gateway_reference from payments order by created_at desc limit 3;`. Tente pagar de novo. O que muda?
3. Imite um serviço que caiu no meio, em um pagamento novo:
   `update payments set status = 'PROCESSING', attempt = 1, processing_started_at = now() where id = 'ID';`. Pague pelo site agora, e de
   novo depois de 1 minuto. A `gateway_reference` tem qual tentativa?
4. `kubectl set env` mudou o Deployment. Compare `kubectl get deployment payment-service -n bidflow -o yaml` com o arquivo em
   `k8s/payment-service`. O que acontece com a variável no próximo `deploy-all`? Desligue com o mesmo comando, terminando em
   `BIDFLOW_PAYMENT_STUB_SIMULATE_FAILURES-`.
