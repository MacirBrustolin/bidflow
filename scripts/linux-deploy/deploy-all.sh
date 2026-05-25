#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" >/dev/null 2>&1 && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/../.." && pwd)"

k8s_dir="$ROOT_DIR/k8s"
kind_config="$k8s_dir/kind/config.yaml"
namespace_file="$k8s_dir/kind/namespace.yaml"

cluster_name="bidflow"

# Create kind cluster if missing
if ! kind get clusters | grep -qx "$cluster_name"; then
  echo "Creating kind cluster '${cluster_name}'..."
  kind create cluster --name "$cluster_name" --config "$kind_config"
else
  echo "Kind cluster '${cluster_name}' already exists."
fi

# Install helm if missing
if ! command -v helm >/dev/null 2>&1; then
  echo "Helm not found. Installing Helm..."
  curl -fsSL https://raw.githubusercontent.com/helm/helm/main/scripts/get-helm-3 | bash
fi

# Install ingress-nginx for kind
kubectl apply -f "https://raw.githubusercontent.com/kubernetes/ingress-nginx/main/deploy/static/provider/kind/deploy.yaml"
kubectl rollout status deployment/ingress-nginx-controller -n ingress-nginx --timeout=300s
kubectl wait --for=condition=available deployment/ingress-nginx-controller -n ingress-nginx --timeout=300s

# Deploy Headlamp
echo "Deploying Headlamp..."
helm repo add headlamp https://kubernetes-sigs.github.io/headlamp/
helm repo update
helm upgrade --install headlamp headlamp/headlamp --namespace kube-system --create-namespace
kubectl wait --for=condition=available deployment/headlamp -n kube-system --timeout=180s
kubectl apply -f "$k8s_dir/headlamp/ingress.yaml"
kubectl apply -f "$k8s_dir/headlamp/admin-user.yaml"

# Build and load images
echo "Building and loading images..."
"$ROOT_DIR/scripts/linux-deploy/build-and-load-images.sh"

# Create namespace
echo "Applying namespace..."
kubectl apply -f "$namespace_file"

# Deploy Postgres
echo "Deploying Postgres..."
kubectl apply -f "$k8s_dir/postgres/secret.yaml" -n bidflow
kubectl apply -f "$k8s_dir/postgres/init-db.yaml" -n bidflow
kubectl apply -f "$k8s_dir/postgres/deployment.yaml" -n bidflow
kubectl apply -f "$k8s_dir/postgres/service.yaml" -n bidflow
kubectl wait --for=condition=available --timeout=120s deployment/postgres -n bidflow

# Deploy Keycloak
echo "Deploying Keycloak..."
kubectl apply -f "$k8s_dir/keycloak/secret.yaml" -n bidflow
kubectl apply -f "$k8s_dir/keycloak/realm-configmap.yaml" -n bidflow
kubectl apply -f "$k8s_dir/keycloak/deployment.yaml" -n bidflow
kubectl apply -f "$k8s_dir/keycloak/service.yaml" -n bidflow
kubectl apply -f "$k8s_dir/keycloak/ingress.yaml" -n bidflow
kubectl wait --for=condition=available --timeout=180s deployment/keycloak -n bidflow

# Deploy Config Server
echo "Deploying Config Server..."
kubectl apply -f "$k8s_dir/config-server/config-repo-configmap.yaml" -n bidflow
kubectl apply -f "$k8s_dir/config-server/deployment.yaml" -n bidflow
kubectl apply -f "$k8s_dir/config-server/service.yaml" -n bidflow
kubectl apply -f "$k8s_dir/config-server/ingress.yaml" -n bidflow
kubectl wait --for=condition=available --timeout=120s deployment/config-server -n bidflow

# Deploy API Gateway
echo "Deploying API Gateway..."
kubectl apply -f "$k8s_dir/api-gateway/configmap.yaml" -n bidflow
kubectl apply -f "$k8s_dir/api-gateway/deployment.yaml" -n bidflow
kubectl apply -f "$k8s_dir/api-gateway/service.yaml" -n bidflow
kubectl apply -f "$k8s_dir/api-gateway/ingress.yaml" -n bidflow
kubectl wait --for=condition=available --timeout=120s deployment/api-gateway -n bidflow

# Deploy Strimzi operator + Kafka
echo "Deploying Strimzi operator and Kafka cluster..."
kubectl create namespace kafka --dry-run=client -o yaml | kubectl apply -f -
kubectl apply -f "https://strimzi.io/install/latest?namespace=kafka" -n kafka
kubectl rollout status deployment/strimzi-cluster-operator -n kafka --timeout=120s
kubectl apply -f "$k8s_dir/kafka/deployment.yaml"
kubectl wait --for=condition=Ready kafka/kafka-cluster -n kafka --timeout=120s
kubectl apply -f "$k8s_dir/kafka/topics.yaml"

# Deploy microservices
echo "Deploying BidFlow microservices..."
kubectl apply -f "$k8s_dir/auction-service/deployment.yaml" -n bidflow
kubectl apply -f "$k8s_dir/auction-service/service.yaml" -n bidflow
kubectl apply -f "$k8s_dir/bid-service/deployment.yaml" -n bidflow
kubectl apply -f "$k8s_dir/bid-service/service.yaml" -n bidflow
kubectl apply -f "$k8s_dir/notification-service/deployment.yaml" -n bidflow
kubectl apply -f "$k8s_dir/notification-service/service.yaml" -n bidflow
kubectl apply -f "$k8s_dir/payment-service/deployment.yaml" -n bidflow
kubectl apply -f "$k8s_dir/payment-service/service.yaml" -n bidflow
kubectl rollout restart deployment/config-server -n bidflow
kubectl rollout restart deployment/api-gateway -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/auction-service -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/bid-service -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/notification-service -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/payment-service -n bidflow

# Deploy Conduktor Console
echo "Deploying Conduktor Console..."
kubectl apply -f "$k8s_dir/conduktor-console/deployment.yaml" -n kafka
kubectl apply -f "$k8s_dir/conduktor-console/service.yaml" -n kafka
kubectl apply -f "$k8s_dir/conduktor-console/ingress.yaml" -n kafka
kubectl wait --for=condition=available deployment/conduktor-console -n kafka --timeout=120s

# Deploy Frontend
echo "Deploying Frontend..."
kubectl apply -f "$k8s_dir/frontend/deployment.yaml" -n bidflow
kubectl apply -f "$k8s_dir/frontend/service.yaml" -n bidflow
kubectl apply -f "$k8s_dir/frontend/ingress.yaml" -n bidflow
kubectl wait --for=condition=available --timeout=120s deployment/frontend -n bidflow

echo "Deployment finished. App: http://app.local Conduktor Console: http://conduktor-console.local Keycloak: http://keycloak.local Headlamp: http://k8s.local"
