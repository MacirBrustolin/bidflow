# BidFlow Live Auction Microservices

## Architecture

Three Spring Boot services integrate with the existing platform (config-server, API gateway, Keycloak, PostgreSQL,
Kafka):

| Service                  | Responsibility                                  | Keycloak roles        |
|--------------------------|-------------------------------------------------|-----------------------|
| **auction-service**      | Create/manage auctions, start/end live sessions | `SELLER`, `ADMIN`     |
| **bid-service**          | Place bids, list bid history                    | `BIDDER`, `ADMIN`     |
| **notification-service** | Kafka → WebSocket (STOMP) for the UI            | JWT required on STOMP CONNECT |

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
```

### Platform hardening

- **Flyway** — schema managed under `src/main/resources/db/migration` (`ddl-auto: validate`).
- **Transactional outbox** — Kafka events are written to `outbox_messages` in the same DB transaction, then relayed every 2s.
- **Correlation IDs** — `X-Correlation-Id` on HTTP (gateway → services) and Kafka headers; included in log patterns.
- **Metrics** — Prometheus scrape at `/actuator/prometheus` (see `k8s/monitoring/servicemonitor-bidflow.yaml`).
- **Gateway resilience** — Resilience4j circuit breakers on auction, bid, and WebSocket routes.
- **WebSocket auth** — STOMP `CONNECT` must include `Authorization: Bearer {token}` (the Angular app sends this automatically).

### Angular frontend

An Angular 21 SPA lives in `frontend/`. It uses Keycloak (`bidflow-web` client), proxies API/WebSocket through the dev
server, and subscribes to live auction topics.

```powershell
cd frontend
npm install
npm start
# http://localhost:4200
```

See `frontend/README.md` for details.