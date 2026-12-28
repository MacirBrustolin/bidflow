# 3.2. Lances simultâneos

## O problema

Um leilão é disputado: muita gente mexe no mesmo registro no mesmo segundo. O código seguia o caminho natural, **ler, decidir e
gravar**. Ele funciona com uma pessoa por vez e falha com duas:

```text
encerramento: lê o leilão (200, Ana) ---- pergunta o vencedor ao bid-service ---- grava tudo (200, Ana, ENDED)
lance de Bia:                             lê (200), aceita 500, grava
```

A gravação do encerramento cobre a de Bia. O lance dela foi aceito, e sumiu. Isso se chama **atualização perdida** (*lost
update*).

Havia mais dois defeitos parecidos:

- **Incremento ignorado.** Com o preço em 100 e o incremento em 10, lances simultâneos de 110, 111 e 112 liam todos o preço 100, e
  mais de um passava. Depois do primeiro, o próximo deveria ser de pelo menos 120.
- **Lance atrasado.** Uma tarefa encerra os leilões vencidos a cada 5 segundos. Nesse intervalo, o leilão já vencido ainda aceitava
  lances.

## As opções

| Opção | Como funciona | Quando usar |
|---|---|---|
| `UPDATE ... WHERE preço < :novo` | O banco confere e grava em um passo só | Quando a regra cabe em um `WHERE` |
| Trava otimista (`@Version`) | Quem grava por último descobre que perdeu e tenta de novo | Conflito raro, como a edição de um cadastro |
| **Trava pessimista (`SELECT ... FOR UPDATE`)** | Quem chega depois espera a vez | Conflito frequente, com transação curta |
| Fila por leilão (Kafka, com o leilão como chave) | Um consumidor trata os lances em ordem | Volume muito alto, e o usuário pode esperar a resposta |

O projeto já usava a primeira para o preço, mas ela não cobria o incremento, o prazo nem o encerramento. Escolhemos a trava
pessimista: conflito é o normal em um leilão, e com a otimista muitos lances seriam refeitos justo no fim.

## Como funciona

`findByIdForUpdate` lê o leilão e tranca a linha até o fim da transação. Lance, encerramento, início, edição e aviso de "encerrando"
passam todos por ela. A trava só protege se **todos** que gravam a usarem.

Três cuidados:

1. **Nenhuma chamada de rede com a linha trancada.** O encerramento pergunta ao `bid-service` *antes* da trava. Senão, um
   `bid-service` lento pararia todos os lances do leilão.
2. **Decidir de novo depois da trava.** O que foi lido antes pode ter mudado. Se o lance que o `bid-service` informou não é mais o
   maior, ele não vira o vencedor.
3. **Uma trava por vez.** A tarefa que encerra leilões agora usa uma transação para cada um. Isso também deixa duas réplicas rodarem
   a tarefa juntas: a segunda espera, vê que o leilão já terminou e segue.

O prazo agora é conferido no próprio lance, pelo relógio. A tarefa só faz a limpeza.

## O que isso custa

- **Os lances do mesmo leilão entram em fila.** Cada um espera o anterior gravar, o que leva poucos milissegundos. Leilões
  diferentes não se esperam.
- **O nome do vencedor pode faltar.** Se um lance entrar bem no meio do encerramento, o pedido sai com o comprador e o valor certos,
  mas sem o nome, como já acontece no encerramento automático.
- **O problema entre serviços continua.** A trava vale dentro do banco do `auction-service`. Se ele aceitar o preço e o
  `bid-service` falhar ao gravar o lance, sobra um preço sem lance. Nenhuma trava resolve isso, porque são dois bancos. É o assunto
  da saga, no passo 4.

## Exercício no cluster

Atualize o serviço com `redeploy.sh auction-service`. No site, crie e inicie um leilão com `seller1`, com preço 100, e copie o id
do endereço da página. Entre no banco:

```bash
kubectl exec -it -n bidflow deployment/postgres -- psql -U keycloak -d auction
```

1. Tranque a linha você mesmo e deixe o terminal aberto:

   ```sql
   begin;
   select current_price from auctions where id = 'ID-DO-LEILAO' for update;
   ```

   Agora dê um lance com `bidder1`. O que acontece? Tente também abrir a página do leilão: por que a leitura não espera?
2. Com o lance parado, veja quem espera, em outro `psql`:

   ```sql
   select pid, wait_event_type, left(query, 60) from pg_stat_activity where wait_event_type = 'Lock';
   ```

3. O gateway desiste em 5 segundos e o site mostra um erro. Digite `commit;` no primeiro terminal e recarregue a página. O lance
   entrou? O que o usuário faria depois daquele erro, e para que serve o cabeçalho `Idempotency-Key`?
4. Repita trancando um leilão e dando um lance em **outro**. Ele espera?
5. Leia `AuctionConcurrencyTest`. Troque `getRequiredForUpdate` por `getRequired` em `acceptBid` e rode o teste. Qual deles falha?
