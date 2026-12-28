#!/usr/bin/env bash
# Percorre o caminho feliz do BidFlow: login -> leilão -> lance -> encerramento -> pagamento.
# Requisitos: bash, curl, jq e o ambiente no ar.
#   Kind (padrão):  ./scripts/smoke-test.sh
#   Docker Compose: BASE_URL=http://localhost:4200 ./scripts/smoke-test.sh
set -euo pipefail

BASE_URL="${BASE_URL:-http://app.local}"
# Vai em todas as requisições e aparece nos logs de todos os serviços por onde elas passam
CORRELATION_ID="${CORRELATION_ID:-smoke-$(date +%s)}"

step() { echo "==> $*"; }
fail() { echo "FALHOU: $*" >&2; exit 1; }

login() {
  curl -fsS "$BASE_URL/auth/realms/bidflow/protocol/openid-connect/token" \
    -d grant_type=password -d client_id=bidflow-web -d "username=$1" -d password=password \
    | jq -er .access_token
}

# api <token> <método> <caminho> [corpo]
api() {
  local args=(-fsS -X "$2" -H "Authorization: Bearer $1" -H "X-Correlation-Id: $CORRELATION_ID")
  if [ $# -ge 4 ]; then
    args+=(-H "Content-Type: application/json" -d "$4")
  fi
  curl "${args[@]}" "$BASE_URL/api$3"
}

# Os serviços conversam por eventos, então o resultado demora um pouco para aparecer.
# wait_until <descrição> <comando...>
wait_until() {
  local description="$1"; shift
  for _ in $(seq 1 30); do
    if "$@" > /dev/null 2>&1; then return 0; fi
    sleep 1
  done
  fail "$description não aconteceu em 30 s"
}

step "Login de seller1 e bidder1"
seller="$(login seller1)"
bidder="$(login bidder1)"

step "Criar e iniciar um leilão"
auction="$(api "$seller" POST /auctions '{"title":"Smoke test","startingPrice":100,"minBidIncrement":10}' | jq -er .id)"
api "$seller" POST "/auctions/$auction/start" | jq -e '.status == "LIVE"' > /dev/null || fail "leilão não iniciou"

step "Dar um lance de 150"
api "$bidder" POST /bids "{\"auctionId\":\"$auction\",\"amount\":150}" | jq -e '.amount == 150' > /dev/null || fail "lance recusado"

step "Encerrar o leilão"
api "$seller" POST "/auctions/$auction/end" | jq -e '.status == "ENDED"' > /dev/null || fail "leilão não encerrou"
order="$(api "$bidder" GET /orders | jq -er --arg id "$auction" '.[] | select(.auctionId == $id) | .id')"

payment_exists() { api "$bidder" GET "/payments/by-order/$order"; }
order_is_paid() { api "$bidder" GET "/orders/$order" | jq -e '.status == "PAID"'; }

step "Esperar o payment-service receber ORDER_CREATED pelo Kafka"
wait_until "a criação do pagamento" payment_exists

step "Pagar e esperar o auction-service receber PAYMENT_COMPLETED"
api "$bidder" POST "/payments/by-order/$order/confirm" | jq -e '.status == "SUCCEEDED"' > /dev/null || fail "pagamento recusado"
wait_until "a confirmação do pedido" order_is_paid

# Só chega se o notification-service processar AUCTION_ENDED, que ainda não tem pedido, sem travar
winner_was_notified() {
  api "$bidder" GET /notifications | jq -e --arg id "$auction" 'any(.[]; .auctionId == $id and .type == "AUCTION_WON")'
}
step "Esperar o aviso de vitória do notification-service"
wait_until "o aviso ao vencedor" winner_was_notified

echo "OK: o pedido $order foi pago."
echo "Id de correlação desta execução: $CORRELATION_ID"
