# BidFlow Live Auction Microservices

## Architecture

Three Spring Boot services integrate with the existing platform (config-server, API gateway, Keycloak, PostgreSQL,
Kafka):

| Service                  | Responsibility                                  | Keycloak roles        |
|--------------------------|-------------------------------------------------|-----------------------|
| **auction-service**      | Create/manage auctions, start/end live sessions | `SELLER`, `ADMIN`     |
| **bid-service**          | Place bids, list bid history (hexagonal architecture) | `BIDDER`, `ADMIN`     |
| **notification-service** | Kafka → WebSocket (STOMP) for the UI            | JWT required on STOMP CONNECT |
| **payment-service**      | Checkout payments (hexagonal architecture)      | `BIDDER`, `ADMIN` (buyer pays) |

### Event flow

```
SELLER → POST /api/auctions          → auction-service → Kafka bidflow.auction.events
SELLER → POST /api/auctions/{id}/start
BIDDER → POST /api/bids              → bid-service → Kafka bidflow.bid.events
                                              ↓
                         auction-service (updates current price)
                         notification-service → WebSocket /topic/auctions/{id}, /user/queue/notifications
SELLER → POST /api/auctions/{id}/end → auction-service → AUCTION_ENDED event
```

### Kafka topics

- `bidflow.bid.events` — bid placed
- `bidflow.auction.events` — created, started, ended, price updated, order created
- `bidflow.payment.events` — payment completed / failed

## API (via gateway `http://api.local`)

Obtain a JWT from Keycloak (`bidflow` realm, password grant or browser flow):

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
GET /api/bids/leader?auctionId={uuid}

Optional header on `POST /api/bids`:
`Idempotency-Key: <unique-key>` — safe retries return `200` with the original bid.

Optional body field `maxAmount` — enables proxy bidding up to that ceiling.

```http
POST /api/bids
{"auctionId":"...","amount":150.00,"maxAmount":200.00}
```

### Payments (bidder / admin)

```http
GET  /api/payments
GET  /api/payments/by-order/{orderId}
POST /api/payments/by-order/{orderId}/confirm
```

Payments are created from `ORDER_CREATED` on `bidflow.auction.events`. Confirming publishes `PAYMENT_COMPLETED` on `bidflow.payment.events` and auction-service marks the order `PAID`. A declined payment returns `402` and publishes `PAYMENT_FAILED`; the order stays open and the buyer can try again.

`PUT /api/auctions/{id}` — edit draft auctions (title, description, starting price, min increment, scheduled end).

List filters: `GET /api/auctions?status=LIVE`, `GET /api/auctions?sellerId={sub}` (My auctions).

## Local access

| What                     | Kind                                                | Docker Compose          |
|--------------------------|-----------------------------------------------------|-------------------------|
| Frontend                 | http://app.local                                    | http://localhost:4200   |
| API gateway              | http://api.local                                    | http://localhost:8085   |
| Keycloak (admin / admin) | http://keycloak.local                               | http://localhost:8080   |
| Conduktor (Kafka UI)     | http://conduktor.local                              | not included            |
| Headlamp (cluster UI)    | http://k8s.local                                    | not included            |
| Grafana (admin / prom-operator) | http://grafana.local, after `k8s/monitoring/deploy.sh` | not included |
| Prometheus               | http://prometheus.local, after `k8s/monitoring/deploy.sh` | not included      |
| Postgres                 | `kubectl port-forward svc/postgres 5432:5432 -n bidflow` | `localhost:5432`   |
| Kafka                    | `kafka-cluster-kafka-bootstrap.kafka.svc:9092`, inside the cluster | `localhost:9092` |

Conduktor signs in with `admin@bidflow.local` / `Conduktor123!`. Headlamp asks for a token:
`kubectl create token headlamp-admin -n kube-system`.

### Test users

All of them use the password `password`.

| User      | Role     | Can                                  |
|-----------|----------|--------------------------------------|
| `seller1` | `SELLER` | Create, start and end auctions       |
| `bidder1` | `BIDDER` | Place bids and pay                   |
| `admin1`  | `ADMIN`  | Everything                           |

To get a token without the frontend, go through its `/auth` path, so that the token issuer matches the one the services
expect:

```bash
curl -s http://app.local/auth/realms/bidflow/protocol/openid-connect/token \
  -d grant_type=password -d client_id=bidflow-web -d username=seller1 -d password=password
```
