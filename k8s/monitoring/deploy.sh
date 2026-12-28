#!/usr/bin/env bash
# Instala o Prometheus e o Grafana no cluster e ensina os dois a olhar o BidFlow. Rode depois do deploy-all.sh.
set -euo pipefail

cd "$(dirname "$0")"

# A versão é fixa pelo mesmo motivo da imagem do Kind: sem ela, o resultado muda de um dia para o outro.
helm upgrade --install kind-prometheus kube-prometheus-stack \
  --repo https://prometheus-community.github.io/helm-charts --version 96.11.1 \
  --namespace monitoring --create-namespace \
  -f config.yaml --wait --timeout 10m

# Os ServiceMonitors antigos, um por serviço, não encontravam nenhum alvo.
kubectl delete servicemonitor auction-service bid-service notification-service api-gateway -n bidflow --ignore-not-found
kubectl apply -k .

echo "Prometheus: http://prometheus.local  Grafana: http://grafana.local (admin / prom-operator)"
