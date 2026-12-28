#!/usr/bin/env bash
# Assina um destino do WebSocket como um usuário de teste e mostra o que chega.
#   ./scripts/ws-listen.sh bidder1 /user/queue/notifications
#   ./scripts/ws-listen.sh bidder1 /topic/auctions/ID-DO-LEILAO 60
# Usa o SockJS, que o site também usa: ele transporta as mensagens por requisições HTTP comuns quando é preciso.
set -euo pipefail

BASE_URL="${BASE_URL:-http://app.local}"
user="${1:?Uso: $0 <usuário> <destino> [segundos]}"
destination="${2:?Uso: $0 <usuário> <destino> [segundos]}"
seconds="${3:-30}"

token="$(curl -fsS "$BASE_URL/auth/realms/bidflow/protocol/openid-connect/token" \
  -d grant_type=password -d client_id=bidflow-web -d "username=$user" -d password=password | jq -er .access_token)"
session="$BASE_URL/ws/000/ws-listen-$$-$RANDOM"

# send <frame STOMP>: cada frame termina com um byte nulo
send() { jq -cn --arg frame "$1" '[$frame + "\u0000"]' | curl -fsS "$session/xhr_send" -H 'Content-Type: application/json' -d @-; }
receive() { curl -s -X POST --max-time "$1" "$session/xhr" || true; }

receive 5 > /dev/null # abre a sessão
send $'CONNECT\naccept-version:1.2\nhost:bidflow\nAuthorization:Bearer '"$token"$'\n\n'
receive 10 | jq -Rr 'ltrimstr("a") | fromjson? | .[]' | head -1
send $'SUBSCRIBE\nid:1\ndestination:'"$destination"$'\n\n'
echo "Ouvindo $destination como $user por $seconds s"

end=$((SECONDS + seconds))
while [ $SECONDS -lt $end ]; do
  answer="$(receive $((end - SECONDS)))"
  case "$answer" in
    a*) jq -Rr 'ltrimstr("a") | fromjson? | .[]' <<< "$answer" | tr -d '\000' ;;
    c*) echo "O servidor encerrou a conexão."; exit 1 ;;
  esac
done
