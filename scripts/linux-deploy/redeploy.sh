#!/usr/bin/env bash
# Leva para o cluster Kind o código novo de um ou mais serviços, sem refazer o deploy inteiro.
# Uso: ./scripts/linux-deploy/redeploy.sh bid-service [auction-service ...]
set -euo pipefail

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
valid=" config-server api-gateway auction-service bid-service notification-service payment-service frontend "

if [ $# -eq 0 ]; then
  echo "Uso: $0 <serviço> [<serviço> ...]" >&2
  echo "Serviços:$valid" >&2
  exit 1
fi

for service in "$@"; do
  if [[ "$valid" != *" $service "* ]]; then
    echo "Serviço desconhecido: $service. Use um destes:$valid" >&2
    exit 1
  fi
done

for service in "$@"; do
  image="bidflow/$service:0.0.1"
  echo "==> $service"
  # 1. Monta a imagem no Docker da sua máquina.
  docker build -t "$image" "$ROOT_DIR/$service"
  # 2. Copia a imagem para dentro do nó do Kind, que não enxerga as imagens da sua máquina.
  kind load docker-image "$image" --name bidflow
  if [ "$service" = config-server ]; then
    kubectl apply -k "$ROOT_DIR/k8s/config-server"
  else
    # Leva também o que mudou nos manifestos, como o número de réplicas.
    kubectl apply -f "$ROOT_DIR/k8s/$service" -n bidflow
  fi
  # 3. A tag não mudou, então o Kubernetes não percebe a diferença. O restart cria pods novos.
  kubectl rollout restart "deployment/$service" -n bidflow
  kubectl rollout status "deployment/$service" -n bidflow --timeout=300s
done
