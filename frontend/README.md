# BidFlow Web (Angular 21)

Single-page app for the BidFlow auction microservices platform.

## Features

- In-app login form (Keycloak password grant, no redirect to Keycloak UI)
- REST API via same-origin proxy (`/api` → API gateway; in K8s the frontend nginx pod proxies internally)
- Live bids and auction events over STOMP/SockJS (`/ws` → notification-service)
- Role-aware UI (`SELLER`, `BIDDER`, `ADMIN`) with route guards
- My auctions, edit draft, scheduled end, minimum bid increment
- Idempotent bids, outbid indicator, confirm-before-end for sellers
- Guest browsing of ended auctions (public API)
- Playwright e2e: `npm run e2e`

## Prerequisites

1. BidFlow stack running in Kubernetes (`app.local`, `api.local`, `keycloak.local` in hosts file).
2. Keycloak client **`bidflow-web`** must have **Direct access grants** enabled (for the in-app login form).
   - On an **existing** cluster, run:
     ```powershell
     .\scripts\keycloak\configure-web-client.ps1
     ```
   - The dev server proxies `/auth` → `keycloak.local` for token requests.

## Run locally

```powershell
cd frontend
npm install
npm start
```

Open http://localhost:4200

Open **http://app.local** when using the frontend Kubernetes deployment (API/auth/ws are proxied by nginx in the pod).

For local `npm start`, the dev server proxies `/api`, `/ws`, and `/auth` to `http://api.local` / `keycloak.local` (see `proxy.conf.json`).

## Test users

| User    | Password | Role   |
|---------|----------|--------|
| seller1 | password | SELLER |
| bidder1 | password | BIDDER |
| admin1  | password | ADMIN  |

Typical flow:

1. Sign in as **seller1** → Create auction → Start live session.
2. Sign in as **bidder1** (another browser/incognito) → Open auction → Place bid.
3. Watch the live event feed update in real time.

## Build

```powershell
npm run build
```

Output: `dist/bidflow-web/browser`
