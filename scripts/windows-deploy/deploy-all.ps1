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
kubectl apply -f "https://raw.githubusercontent.com/kubernetes/ingress-nginx/controller-v1.15.1/deploy/static/provider/kind/deploy.yaml"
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

# On a cluster that already runs BidFlow, the manifests may not change, so the pods must be
# restarted at the end to pick up the new images and configuration.
$alreadyDeployed = [bool](kubectl get deployment/api-gateway -n bidflow --ignore-not-found -o name)

# Build and load images
Write-Host "Building and loading images..." -ForegroundColor Yellow
& $buildImagesScript

# Create namespace
Write-Host "Applying namespace..." -ForegroundColor Yellow
kubectl apply -f $namespaceFile

# Deploy Postgres
Write-Host "Deploying Postgres..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "postgres\secret.yaml") -n bidflow
kubectl apply -k (Join-Path $k8sDir "postgres")
kubectl apply -f (Join-Path $k8sDir "postgres\pvc.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "postgres\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "postgres\service.yaml") -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/postgres -n bidflow

# Deploy Redis
Write-Host "Deploying Redis..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "redis") -n bidflow
kubectl rollout status deployment/redis -n bidflow --timeout=180s

# Deploy Keycloak
Write-Host "Deploying Keycloak..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "keycloak\secret.yaml") -n bidflow
kubectl apply -k (Join-Path $k8sDir "keycloak")
kubectl apply -f (Join-Path $k8sDir "keycloak\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "keycloak\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "keycloak\ingress.yaml") -n bidflow
kubectl wait --for=condition=available --timeout=600s deployment/keycloak -n bidflow
# A finished Job cannot be changed, so the previous one is removed first
kubectl delete job keycloak-sync-realm -n bidflow --ignore-not-found
kubectl apply -f (Join-Path $k8sDir "keycloak\sync-realm-job.yaml") -n bidflow
kubectl wait --for=condition=complete --timeout=180s job/keycloak-sync-realm -n bidflow

# Deploy Config Server
Write-Host "Deploying Config Server..." -ForegroundColor Yellow
kubectl apply -k (Join-Path $k8sDir "config-server")
kubectl apply -f (Join-Path $k8sDir "config-server\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "config-server\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "config-server\ingress.yaml") -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/config-server -n bidflow

# Deploy API Gateway
Write-Host "Deploying API Gateway..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "api-gateway\configmap.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "api-gateway\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "api-gateway\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "api-gateway\ingress.yaml") -n bidflow
kubectl wait --for=condition=available --timeout=300s deployment/api-gateway -n bidflow

# Deploy Strimzi operator + Kafka
Write-Host "Deploying Strimzi operator and Kafka cluster..." -ForegroundColor Yellow
kubectl create namespace kafka --dry-run=client -o yaml | kubectl apply -f -
kubectl apply -k (Join-Path $k8sDir "kafka\operator")
kubectl rollout status deployment/strimzi-cluster-operator -n kafka --timeout=300s
kubectl apply -f (Join-Path $k8sDir "kafka\deployment.yaml")
kubectl wait --for=condition=Ready kafka/kafka-cluster -n kafka --timeout=900s
kubectl apply -f (Join-Path $k8sDir "kafka\topics.yaml")
kubectl wait --for=condition=Ready kafkatopic --all -n kafka --timeout=120s

# Deploy microservices
Write-Host "Deploying BidFlow microservices..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "auction-service\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "auction-service\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "bid-service\secret.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "bid-service\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "bid-service\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "notification-service\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "notification-service\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "payment-service\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "payment-service\service.yaml") -n bidflow
if ($alreadyDeployed) {
    # config-server first: the other services read their configuration from it when they start
    kubectl rollout restart deployment/config-server -n bidflow
    kubectl rollout status deployment/config-server -n bidflow --timeout=300s
    kubectl rollout restart deployment/api-gateway deployment/auction-service deployment/bid-service deployment/notification-service deployment/payment-service -n bidflow
    kubectl rollout status deployment/api-gateway -n bidflow --timeout=300s
}
kubectl rollout status deployment/auction-service -n bidflow --timeout=300s
kubectl rollout status deployment/bid-service -n bidflow --timeout=300s
kubectl rollout status deployment/notification-service -n bidflow --timeout=300s
kubectl rollout status deployment/payment-service -n bidflow --timeout=300s

# Deploy Conduktor Console
Write-Host "Deploying Conduktor Console..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "conduktor-console\deployment.yaml") -n kafka
kubectl apply -f (Join-Path $k8sDir "conduktor-console\service.yaml") -n kafka
kubectl apply -f (Join-Path $k8sDir "conduktor-console\ingress.yaml") -n kafka
kubectl wait --for=condition=available deployment/conduktor-console -n kafka --timeout=600s

# Deploy Frontend
Write-Host "Deploying Frontend..." -ForegroundColor Yellow
kubectl apply -f (Join-Path $k8sDir "frontend\deployment.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "frontend\service.yaml") -n bidflow
kubectl apply -f (Join-Path $k8sDir "frontend\ingress.yaml") -n bidflow
if ($alreadyDeployed) {
    kubectl rollout restart deployment/frontend -n bidflow
}
kubectl rollout status deployment/frontend -n bidflow --timeout=120s

# Ready pods are not enough: ingress-nginx takes a few seconds to load a new route and answers 503 until then
Write-Host "Waiting for http://app.local to answer..."
for ($attempt = 1; $attempt -le 60; $attempt++) {
    curl.exe -fs -o NUL --max-time 5 -H "Host: app.local" http://127.0.0.1/
    if ($LASTEXITCODE -eq 0) { break }
    if ($attempt -eq 60) { throw "http://app.local did not answer. Check: kubectl get ingress,endpointslices -n bidflow" }
    Start-Sleep -Seconds 2
}

Write-Host "Deployment finished. App: http://app.local Conduktor Console: http://conduktor.local Keycloak: http://keycloak.local Headlamp: http://k8s.local" -ForegroundColor Green