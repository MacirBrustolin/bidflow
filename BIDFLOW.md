# BidFlow Live Auction Microservices

## Architecture

Three Spring Boot services integrate with the existing platform (config-server, API gateway, Keycloak, PostgreSQL,
Kafka):

| Service                  | Responsibility                                  | Keycloak roles        |
|--------------------------|-------------------------------------------------|-----------------------|
| **auction-service**      | Create/manage auctions, start/end live sessions | `SELLER`, `ADMIN`     |
| **bid-service**          | Place bids, list bid history                    | `BIDDER`, `ADMIN`     |
| **notification-service** | Kafka → WebSocket (STOMP) for the UI            | Public `/ws` endpoint |

### Event flow

```
SELLER → POST /api/auctions          → auction-service → Kafka bidflow.auction.events
SELLER → POST /api/auctions/{id}/start
BIDDER → POST /api/bids              → bid-service → Kafka bidflow.bid.events
                                              ↓
                         auction-service (updates current price)
                         notification-service → WebSocket /topic/auctions.{id}
SELLER → POST /api/auctions/{id}/end → auction-service → AUCTION_ENDED event
```

### Kafka topics

- `bidflow.bid.events` — bid placed
- `bidflow.auction.events` — created, started, ended, price updated

## API (via gateway `http://api.local`)

Obtain a JWT from Keycloak (`bidflow` realm, password grant or browser flow):

```bash
TOKEN=$(curl -s -X POST "http://keycloak.local/realms/bidflow/protocol/openid-connect/token" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=password" \
  -d "client_id=bidflow-api-gateway" \
  -d "username=seller1" \
  -d "password=password" | jq -r .access_token)
```

### Auctions (vendor / admin)

```http
POST /api/auctions
Authorization: Bearer {token}
{"title":"Vintage watch","description":"...","startingPrice":100.00}

POST /api/auctions/{id}/start
POST /api/auctions/{id}/end
GET  /api/auctions
GET  /api/auctions/{id}
```

### Bids (bidder / admin)

```http
POST /api/bids
Authorization: Bearer {token}
{"auctionId":"...","amount":150.00}

GET /api/bids?auctionId={uuid}
```

### Angular frontend

An Angular 21 SPA lives in `frontend/`. It uses Keycloak (`bidflow-web` client), proxies API/WebSocket through the dev server, and subscribes to live auction topics.

```powershell
cd frontend
npm install
npm start
# http://localhost:4200
```

See `frontend/README.md` for details.

### WebSocket (frontend)

Connect with SockJS/STOMP to `http://api.local/ws`, subscribe to:

**SockJS needs HTTP** (`GET /ws/info`) before the WebSocket upgrade. Ingress routes `/ws` **directly** to `notification-service` (not through the API gateway).

Serve the test page over HTTP (not `file://` — opening the HTML as a file causes *Lost connection*):

```powershell
cd scripts
python -m http.server 3000
# open http://localhost:3000/test-ws.html
```

```
/topic/auctions.{auctionId}
```

Message envelope:

```json
{
  "type": "BID_PLACED | AUCTION_STARTED | AUCTION_ENDED | AUCTION_PRICE_UPDATED",
  "payload": {
    ...
  },
  "timestamp": "..."
}
```

## Test users (Keycloak)

Users live in realm **`bidflow`** (not `master`). Open http://keycloak.local → top-left realm dropdown → **bidflow** → Users.

| User    | Password | Role            |
|---------|----------|-----------------|
| seller1 | password | SELLER (vendor) |
| bidder1 | password | BIDDER          |
| admin1  | password | ADMIN           |

If users are missing (realm import only runs on first Keycloak start), seed them:

```powershell
.\scripts\keycloak\seed-users.ps1
```

Admin login for the script: `admin` / `admin` (from `k8s/keycloak/secret.yaml`).

### Postman: `invalid_grant` / Account is not fully set up

Keycloak blocks the password grant when the user has pending **Required actions** (often **Verify Email**).

**Fix in Admin Console** (`http://keycloak.local` → realm `bidflow` → Users → `seller1`):

1. Set **Email verified** = ON  
2. Tab **Required user actions** → remove all entries → **Save**

Or re-apply the updated realm ConfigMap and recreate the realm (only if you can wipe Keycloak DB data).

### Postman: 401 Unauthorized with a valid-looking token

The JWT `iss` claim must **exactly match** `spring.security.oauth2.resourceserver.jwt.issuer-uri` on the gateway and services.

| Token obtained from | `iss` in JWT | Works? |
|---------------------|--------------|--------|
| `http://keycloak.local/...` | `http://keycloak.local/realms/bidflow` | Yes (configured) |
| `http://keycloak:8080/...` | `http://keycloak:8080/realms/bidflow` | No (from Postman) |
| `http://localhost:30080/...` | `http://localhost:30080/realms/bidflow` | No |

Always request tokens from **`http://keycloak.local`**. Services validate `iss` against that URL but fetch signing keys from `http://keycloak:8080/.../certs` inside the cluster.

**Postman checklist if you still see 401:**

1. Request a **new** token (tokens expire in ~5 minutes).
2. Token URL must be `http://keycloak.local/realms/bidflow/protocol/openid-connect/token` — **not** `localhost:30080` or `keycloak:8080`.
3. Auth type: **Bearer Token** → paste only the access token (not the refresh token).
4. Test **`GET http://api.local/api/me`** first — if this is 401, the token/issuer is still wrong.
5. If `/api/me` is 200 but `/api/auctions` is 401, rebuild/restart the gateway (see below).
6. **403 Forbidden** (not 401) means auth worked but the role is wrong (e.g. `bidder1` cannot create auctions).

After changing config-server, restart:

```powershell
kubectl apply -f k8s/config-server/config-repo-configmap.yaml -n bidflow
kubectl rollout restart deployment config-server api-gateway auction-service bid-service -n bidflow
```

Token request body (Postman / x-www-form-urlencoded):

| Key | Value |
|-----|--------|
| grant_type | password |
| client_id | bidflow-api-gateway |
| username | seller1 |
| password | password |

## Troubleshooting deploy timeouts

`timed out waiting for the condition on deployments/...` means pods never became **Ready** (usually **CrashLoopBackOff**).

Check:

```powershell
kubectl get pods -n bidflow
kubectl logs deployment/auction-service -n bidflow --tail=50
```

**Postgres JDBC URL:** K8s injects `POSTGRES_PORT=tcp://...` for the Service named `postgres`. That broke URLs like `jdbc:postgresql://postgres:tcp://10.x.x.x:5432/auction`. Use env vars `BIDFLOW_DB_HOST` / `BIDFLOW_DB_PORT` (already set in deployments).

**Kafka (notification-service):** avoid configuring `JsonDeserializer` in both `application.yml` and Java config.

After fixes, rebuild and restart:

```powershell
.\scripts\build-and-load-images.ps1
kubectl apply -f k8s/auction-service/deployment.yaml -n bidflow
kubectl apply -f k8s/bid-service/deployment.yaml -n bidflow
kubectl apply -f k8s/notification-service/deployment.yaml -n bidflow
kubectl rollout restart deployment auction-service bid-service notification-service -n bidflow
```