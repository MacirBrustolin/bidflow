#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" >/dev/null 2>&1 && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/../.." && pwd)"
kind_name="bidflow"

echo "[build] Building Docker images (multi-stage will run Maven inside build container)"

echo " - building config-server image..."
docker build -t bidflow/config-server:0.0.1 "$ROOT_DIR/config-server"

echo " - building api-gateway image..."
docker build -t bidflow/api-gateway:0.0.1 "$ROOT_DIR/api-gateway"

echo " - building auction-service image..."
docker build -t bidflow/auction-service:0.0.1 "$ROOT_DIR/auction-service"

echo " - building bid-service image..."
docker build -t bidflow/bid-service:0.0.1 "$ROOT_DIR/bid-service"

echo " - building notification-service image..."
docker build -t bidflow/notification-service:0.0.1 "$ROOT_DIR/notification-service"

echo " - building payment-service image..."
docker build -t bidflow/payment-service:0.0.1 "$ROOT_DIR/payment-service"

echo " - building frontend image..."
docker build -t bidflow/frontend:0.0.1 "$ROOT_DIR/frontend"

echo "[kind] Loading images into kind cluster '${kind_name}'..."
kind load docker-image bidflow/config-server:0.0.1 --name "$kind_name"
kind load docker-image bidflow/api-gateway:0.0.1 --name "$kind_name"
kind load docker-image bidflow/auction-service:0.0.1 --name "$kind_name"
kind load docker-image bidflow/bid-service:0.0.1 --name "$kind_name"
kind load docker-image bidflow/notification-service:0.0.1 --name "$kind_name"
kind load docker-image bidflow/payment-service:0.0.1 --name "$kind_name"
kind load docker-image bidflow/frontend:0.0.1 --name "$kind_name"

echo "Done."
