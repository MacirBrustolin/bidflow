#!/bin/bash
# Leva ao Keycloak o que foi acrescentado em bidflow-realm.json depois da primeira instalação.
# O --import-realm só age quando o realm ainda não existe, e o banco guarda o realm entre um deploy e outro.
# Só acrescenta: o que já existe fica como está, incluindo os usuários e as senhas. Pode rodar quantas vezes quiser.
set -euo pipefail

kcadm() { /opt/keycloak/bin/kcadm.sh "$@" --config /tmp/kcadm.config; }

kcadm config credentials --server "$KEYCLOAK_URL" --realm master \
  --user "$KC_BOOTSTRAP_ADMIN_USERNAME" --password "$KC_BOOTSTRAP_ADMIN_PASSWORD"

result="$(kcadm create partialImport -r bidflow -s ifResourceExists=SKIP -o -f /realm/bidflow-realm.json)"
grep -A2 ADDED <<< "$result" || echo "Nada a acrescentar."

# O emissor (iss) do token passa a ser sempre este, por qualquer endereço que se chegue ao Keycloak.
# Sem isso, o token que o bid-service pede em http://keycloak:8080 seria recusado pelos outros serviços.
kcadm update realms/bidflow -s attributes.frontendUrl=http://keycloak.local
