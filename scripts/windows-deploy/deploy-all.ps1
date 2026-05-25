# scripts\deploy-all.ps1
Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$root = (Resolve-Path "$PSScriptRoot\..\..").Path
$k8sDir = Join-Path $root "k8s"
$kindConfig = Join-Path $k8sDir "kind\config.yaml"
$namespaceFile = Join-Path $k8sDir "kind\namespace.yaml"
$buildImagesScript = Join-Path $root "scripts\windows-deploy\build-and-load-images.ps1"

$clusterName = "bidflow"

# Create kind cluster if missing
$clusters = @()

try {
    $clusters = kind get clusters
}
catch {
    $clusters = @()
}

if (-not ($clusters -contains "bidflow")) {
    Write-Host "Creating kind cluster 'bidflow'..." -ForegroundColor Yellow
    kind create cluster --name bidflow --config $kindConfig
}
else {
    Write-Host "Kind cluster 'bidflow' already exists." -ForegroundColor Yellow
}

if (-not (Get-Command helm -ErrorAction SilentlyContinue)) {
winget install Helm.Helm
}

# Install ingress-nginx for kind
Write-Host "Installing ingress-nginx..." -ForegroundColor Yellow
kubectl apply -f "https://raw.githubusercontent.com/kubernetes/ingress-nginx/main/deploy/static/provider/kind/deploy.yaml"
kubectl rollout status deployment/ingress-nginx-controller -n ingress-nginx --timeout=300s
kubectl wait --for=condition=available deployment/ingress-nginx-controller -n ingress-nginx --timeout=300s

# Deploy Headlamp
Write-Host "Deploying Headlamp..." -ForegroundColor Yellow
helm repo add headlamp https://kubernetes-sigs.github.io/headlamp/
helm repo update
helm upgrade --install headlamp headlamp/headlamp --namespace kube-system --create-namespace
kubectl wait --for=condition=available deployment/headlamp -n kube-system --timeout=180s
kubectl apply -f (Join-Path $k8sDir "headlamp\ingress.yaml")
kubectl apply -f (Join-Path $k8sDir "headlamp\admin-user.yaml")

# Build and load images
Write-Host "Building and loading images..." -ForegroundColor Yellow
& $buildImagesScript

# Create namespace
Write-Host "Applying namespace..." -ForegroundColor Yellow
kubectl apply -f $namespaceFile

# Deploy Postgres
Write-Host "Deploying Postgres..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "postgres\secret.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "postgres\init-db.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "postgres\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "postgres\service.yaml") -n bidflow
kubectl wait --for=condition=available --timeout=120s deployment/postgres -n bidflow

# Deploy Keycloak
Write-Host "Deploying Keycloak..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "keycloak\secret.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "keycloak\realm-configmap.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "keycloak\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "keycloak\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "keycloak\ingress.yaml") -n bidflow
kubectl wait --for=condition=available --timeout=180s deployment/keycloak -n bidflow

# Deploy Config Server
Write-Host "Deploying Config Server..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "config-server\config-repo-configmap.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "config-server\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "config-server\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "config-server\ingress.yaml") -n bidflow
kubectl wait --for=condition=available --timeout=120s deployment/config-server -n bidflow

# Deploy API Gateway
Write-Host "Deploying API Gateway..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "api-gateway\configmap.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "api-gateway\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "api-gateway\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "api-gateway\ingress.yaml") -n bidflow
kubectl wait --for=condition=available --timeout=120s deployment/api-gateway -n bidflow

# Deploy Strimzi operator + Kafka
Write-Host "Deploying Strimzi operator and Kafka cluster..." -ForegroundColor Yellow
kubectl create namespace kafka --dry-run=client -o yaml | kubectl apply -f -
kubectl apply -f "https://strimzi.io/install/latest?namespace=kafka" -n kafka
kubectl rollout status deployment/strimzi-cluster-operator -n kafka --timeout=120s
kubectl apply -f (Join-Path $k8sDir "kafka\deployment.yaml")
kubectl wait --for=condition=Ready kafka/kafka-cluster -n kafka --timeout=120s
kubectl apply -f (Join-Path $k8sDir "kafka\topics.yaml")

# Deploy microservices
Write-Host "Deploying BidFlow microservices..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "auction-service\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "auction-service\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "bid-service\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "bid-service\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "notification-service\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "notification-service\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "payment-service\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "payment-service\service.yaml") -n bidflow
kubectl rollout restart deployment/config-server -n bidflow
kubectl rollout restart deployment/api-gateway -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/auction-service -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/bid-service -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/notification-service -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/payment-service -n bidflow

# Deploy Conduktor Console
Write-Host "Deploying Conduktor Console..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "conduktor-console\deployment.yaml") -n kafka
kubectl apply -f (Join-Path $k8sDir "conduktor-console\service.yaml") -n kafka
kubectl apply -f (Join-Path $k8sDir "conduktor-console\ingress.yaml") -n kafka
kubectl wait --for=condition=available deployment/conduktor-console -n kafka --timeout=120s

# Deploy Frontend
Write-Host "Deploying Frontend..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "frontend\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "frontend\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "frontend\ingress.yaml") -n bidflow
kubectl wait --for=condition=available deployment/frontend -n bidflow --timeout=120s

Write-Host "Deployment finished. App: http://app.local Conduktor Console: http://conduktor-console.local Keycloak: http://keycloak.local Headlamp: http://k8s.local" -ForegroundColor Green