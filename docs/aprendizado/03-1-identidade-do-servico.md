# 3.1. A identidade de um serviço

## O problema

Quando alguém dá um lance, o `bid-service` pede ao `auction-service` que aceite o novo preço. No lance automático não há um
usuário esperando, então existia uma rota especial, protegida só por um cabeçalho:

```http
POST /auctions/{id}/accept-bid-system
X-Bidflow-Internal-Service: bid-service

{"amount": 900, "bidderId": "qualquer pessoa"}
```

Um cabeçalho é um texto que o cliente escreve. O gateway repassava a rota e o cabeçalho, então qualquer usuário logado podia
dar um lance de qualquer valor **em nome de outra pessoa**.

Havia um segundo caminho, mais discreto. No lance comum, o `bid-service` repassava o token do usuário para `accept-bid`. Se o
token do usuário abre a rota, o usuário também pode chamá-la direto: o preço subia sem lance registrado, sem evento e sem passar
pelo limite de lances por minuto.

## Duas perguntas diferentes

- **Quem está chamando?** O `bid-service`. Quem responde é a identidade do serviço, provada com um token.
- **Em nome de quem?** O autor do lance. É um dado do pedido, e vai no corpo.

O código antigo misturava as duas. Agora o `auction-service` só confia no campo `bidderId` porque sabe que quem o preencheu foi o
`bid-service`, que já validou o token do usuário.

## As opções

| Opção | A favor | Contra |
|---|---|---|
| Bloquear a rota no gateway | Uma linha | Qualquer pod do cluster continua podendo chamar |
| Senha fixa no cabeçalho | Simples | Não vence, e quem a vê em um log pode usá-la para sempre |
| `NetworkPolicy` | O próprio cluster barra outros pods | Trabalha com pods e portas, não com rotas: o gateway precisa chegar ao mesmo serviço |
| mTLS, com um *service mesh* | Identidade forte sem mudar o código | Mais uma plataforma inteira para operar |
| **Client credentials (OAuth2)** | Usa o Keycloak que já temos, e o token vence em 5 minutos | O lance passa a depender do Keycloak |

Em produção elas se somam. Aqui escolhemos a última, porque resolve o problema sozinha e reaproveita o que já existe.

## Como funciona

```text
bid-service --(client id + segredo)--> Keycloak
bid-service <--(token com o papel INTERNAL_SERVICE)-- Keycloak
bid-service --(token + bidderId)--> auction-service   confere a assinatura e o papel
```

- No Keycloak, `bid-service` é um cliente com **conta de serviço**. Só ela tem o papel `INTERNAL_SERVICE`, nem o `ADMIN` tem.
- `ServiceIdentityConfig` pede o token, guarda-o em memória e o renova. Não há uma ida ao Keycloak por lance.
- `SecurityConfig` do `auction-service` exige o papel nas duas rotas internas.
- O segredo chega ao pod por um **Secret** do Kubernetes, como variável de ambiente.

## Três detalhes que só aparecem ao rodar

**O emissor do token.** Todo token diz quem o emitiu (`iss`), e os serviços só aceitam `http://keycloak.local/realms/bidflow`.
O Keycloak preenche esse campo com o endereço usado na chamada. O navegador chega por `keycloak.local`, mas o `bid-service`
chega por `http://keycloak:8080`, e o token dele seria recusado. A opção `frontendUrl` do realm fixa o emissor.

Isso revelou uma sobra: o gateway tinha uma configuração de login que nenhum código usava, e ela impedia o gateway de iniciar com
o emissor fixo. Ela saiu, porque o gateway só valida tokens.

**O realm que já existe.** O `--import-realm` só importa na primeira vez. Num cluster já instalado, o cliente novo nunca
apareceria. Por isso o deploy roda um **Job**, `keycloak-sync-realm`, que acrescenta ao Keycloak o que falta e termina. Um
Deployment mantém pods no ar. Um Job roda até dar certo e para.

**A conexão morta.** O CI recria o pod do Postgres e, logo depois, dá um lance. Esse lance falhou: o Keycloak guarda conexões
abertas com o banco, e as antigas tinham morrido com o pod. Ele usava uma delas, não encontrava o cliente e recusava o token.
Agora ele testa a conexão antes de usá-la. O defeito já existia, mas só passou a derrubar lances quando eles começaram a depender
do Keycloak.

## O que isso custa

- **Mais uma dependência.** Sem Keycloak, os lances param quando o token guardado vence.
- **O `bid-service` pode falar por qualquer pessoa.** Se ele for invadido, o papel não ajuda. O padrão *token exchange* resolve
  isso, levando junto a prova de que o usuário participou.
- **O segredo está no repositório**, como as outras senhas deste ambiente de estudo. Em produção, ele viria de um cofre.
- **O Job só acrescenta.** Mudar a senha ou o papel de um cliente que já existe continua sendo manual.

## Exercício no cluster

Desta vez, rode o `deploy-all` inteiro. O `redeploy` troca só o código, e aqui também mudaram o Keycloak e os Secrets.

```bash
token() { curl -s http://app.local/auth/realms/bidflow/protocol/openid-connect/token "$@" | jq -r .access_token; }
claims() { jq -R 'split(".")[1] | gsub("-";"+") | gsub("_";"/") | @base64d | fromjson | {iss, azp, preferred_username, realm_access}'; }

token -d grant_type=password -d client_id=bidflow-web -d username=bidder1 -d password=password | claims
token -d grant_type=client_credentials -d client_id=bid-service -d client_secret=bid-service-secret | claims
```

1. Compare os dois tokens. O que diz que um é de uma pessoa e o outro é de um serviço?
2. Com o token de `bidder1`, chame `POST http://app.local/api/auctions/{id}/accept-bid`. Por que a resposta é 403, e não 401?
   Repita com o token do serviço em um leilão ativo. Ele é aceito, mesmo vindo de fora do cluster. Qual opção da tabela impediria
   isso?
3. Veja o segredo com
   `kubectl get secret bid-service-secret -n bidflow -o jsonpath='{.data.KEYCLOAK_CLIENT_SECRET}' | base64 -d`. Um Secret é
   criptografado?
4. Veja o Job com `kubectl get job,pod -n bidflow` e `kubectl logs -n bidflow job/keycloak-sync-realm`. Por que o pod dele fica
   como `Completed`, e não some nem reinicia?
5. Desligue o Keycloak com `kubectl scale deployment/keycloak -n bidflow --replicas=0`, dê lances por alguns minutos e religue-o
   com `--replicas=1`. Por que os lances não param na hora?
