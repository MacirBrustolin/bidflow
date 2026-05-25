#!/usr/bin/env bash
set -euo pipefail

cluster_name="bidflow"

echo "Removing Kubernetes resources..."

# Headlamp via Helm
if command -v helm >/dev/null 2>&1; then
  helm uninstall headlamp -n kube-system || true
fi

# Remove namespaces criados
kubectl delete namespace bidflow --ignore-not-found=true || true
kubectl delete namespace kafka --ignore-not-found=true || true
kubectl delete namespace ingress-nginx --ignore-not-found=true || true

echo "Deleting kind cluster '${cluster_name}'..."
kind delete cluster --name "$cluster_name" || true

echo "Cleanup finished."