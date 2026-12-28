# 4.1. Arquitetura hexagonal no bid-service

## O problema

O `BidService` guardava as regras do lance: o mínimo, o valor máximo, a disputa automática. Só que ele também conhecia o token do
usuário, os códigos HTTP, a paginação do Spring e as tabelas. Isso custava caro de duas formas:

- **Para testar uma regra**, era preciso simular sete classes técnicas ou subir o Spring com um banco.
- **Para mudar a parte técnica**, era preciso mexer no arquivo das regras. O próximo texto muda onde cada transação começa, e o
  passo 5 troca o limite de lances para o Redis.

## A ideia: as regras no centro, a tecnologia em volta

```text
             entrada                    núcleo                          saída
        ┌──────────────┐   ┌──────────────────────────┐   ┌───────────────────────────┐
 HTTP → │ BidController│ → │ PlaceBidUseCase          │   │ AuctionServiceAdapter     │ → auction-service
        └──────────────┘   │   PlaceBidService        │ → │ BidRepositoryAdapter      │ → Postgres
                           │     Auction, Bid,        │   │ KafkaBidEventPublisher    │ → outbox → Kafka
                           │     ProxyBid             │   │ InMemoryBidRateLimiter    │ → memória
                           └──────────────────────────┘   └───────────────────────────┘
                             domain + application                infrastructure
```

- **Porta** é uma interface do núcleo, escrita nas palavras dele. `AuctionPort` diz "aceite este lance", e não "faça um POST".
- **Adaptador** é a classe que cumpre a porta com uma tecnologia.
- **As dependências apontam para dentro.** O adaptador conhece o núcleo, e o núcleo não conhece o adaptador. Quem junta os dois é
  o `ApplicationConfig`.

O nome "hexagonal" vem do desenho original. O número de lados não importa.

## As opções

| Opção | Vantagem | Desvantagem |
|---|---|---|
| Camadas (controller, service, repository) | Simples e conhecida | O service acaba dependendo do banco e da web |
| Hexagonal com as entidades JPA no domínio | Menos classes | O desenho da tabela passa a mandar nas regras |
| **Hexagonal com domínio puro** | As regras rodam só com Java | Mais classes, e conversão entre elas |

Escolhi a última, porque é a mesma do `payment-service`, e assim dá para comparar os dois. O `auction-service` continua em camadas,
e isso não é um erro: o padrão se paga onde há regra para proteger. O `notification-service`, que só recebe e repassa, ganharia
pouco.

## O que mudou no caminho

**Um lance sumia.** O leilão aceitava o lance do usuário, e o sistema tentava o lance automático de outra pessoa. Se esse fosse
recusado, o código pegava a exceção e seguia em frente. Mas ela tinha atravessado um método `@Transactional`, e nessa hora o Spring
já marca a transação inteira para ser desfeita. O usuário recebia um erro 500, o lance dele não era gravado, e o preço do leilão
continuava alto. Agora só o `PlaceBidService` abre transação, pela porta `TransactionPort`, e uma recusa dessas não a desfaz.

**O nome de uma classe estava no banco.** A outbox grava o tipo do evento, que era o nome completo da classe `BidPlacedEvent`. Ao
mudar a classe de pacote, os eventos pendentes da versão anterior seriam descartados na atualização. Por isso o nome antigo agora é
uma constante. Tudo o que você grava ou publica vira contrato, mesmo sem querer.

**O token do usuário saiu do núcleo.** O serviço lia o leilão com o token de quem deu o lance. Agora lê com a própria identidade,
como já fazia para aceitar o lance.

## A regra que não depende de memória

Um desenho em um texto não impede ninguém de importar uma classe do Spring no domínio. O `ArchitectureTest` impede: ele usa o
ArchUnit para ler as classes compiladas e quebra a build se uma dependência apontar para fora.

## O que isso custa

- **Mais arquivos.** `Bid`, `BidJpaEntity` e `BidResponse` têm quase os mesmos campos. Um campo novo passa pelos três.
- **Mais um passo para ler.** Da chamada à porta até o que ela faz, há uma interface no meio.
- **O teste em memória não basta.** Ele prova as regras. Quem prova o SQL, o JSON e a transação é o teste com Postgres. O defeito do
  lance que sumia só aparecia nele.
- **As falhas do `auction-service` ainda vazam.** O adaptador lança a exceção com o status HTTP, e o núcleo não sabe separar "o
  leilão recusou" de "o leilão não respondeu". Essa diferença é a base da próxima parte, a saga.

## Exercício no cluster

Atualize o serviço com `redeploy.sh bid-service`.

1. Durante a atualização, rode `kubectl get pods -n bidflow -l app=bid-service -w`. O pod antigo sai antes ou depois de o novo ficar
   pronto? O que acontece com um lance enviado nesse momento?
2. Coloque `@Component` em `ProxyBid` e rode `mvn test -Dtest=ArchitectureTest` na pasta `bid-service`. Leia a mensagem.
3. Rode `mvn test -Dtest=PlaceBidServiceTest` e compare o tempo com o do `BidPlaceIntegrationTest`.
4. Escreva um segundo adaptador para `BidEventPublisherPort`, que só registra o evento no log. Que arquivos do núcleo você precisou
   mudar?
5. Copie o `ArchitectureTest` para o `payment-service`. Ele passa?
