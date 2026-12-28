# Instala o Prometheus e o Grafana no cluster e ensina os dois a olhar o BidFlow. Rode depois do deploy-all.ps1.
$ErrorActionPreference = "Stop"
$PSNativeCommandUseErrorActionPreference = $true

# A versão é fixa pelo mesmo motivo da imagem do Kind: sem ela, o resultado muda de um dia para o outro.
helm upgrade --install kind-prometheus kube-prometheus-stack `
    --repo https://prometheus-community.github.io/helm-charts --version 96.11.1 `
    --namespace monitoring --create-namespace `
    -f (Join-Path $PSScriptRoot "config.yaml") --wait --timeout 10m
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

# Os ServiceMonitors antigos, um por serviço, não encontravam nenhum alvo.
kubectl delete servicemonitor auction-service bid-service notification-service api-gateway -n bidflow --ignore-not-found
kubectl apply -k $PSScriptRoot
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "Prometheus: http://prometheus.local  Grafana: http://grafana.local (admin / prom-operator)"
