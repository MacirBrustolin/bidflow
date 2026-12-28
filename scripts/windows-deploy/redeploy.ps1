# Leva para o cluster Kind o código novo de um ou mais serviços, sem refazer o deploy inteiro.
# Uso: .\scripts\windows-deploy\redeploy.ps1 bid-service [auction-service ...]
param(
    [Parameter(Mandatory = $true, ValueFromRemainingArguments = $true)]
    [ValidateSet("config-server", "api-gateway", "auction-service", "bid-service", "notification-service", "payment-service", "frontend")]
    [string[]]$Services
)

$ErrorActionPreference = "Stop"
$root = (Resolve-Path (Join-Path $PSScriptRoot "../..")).Path

# Comandos externos que falham não interrompem o PowerShell sozinhos.
function Assert-Success([string]$step) {
    if ($LASTEXITCODE -ne 0) { throw "Falhou: $step" }
}

foreach ($service in $Services) {
    $image = "bidflow/${service}:0.0.1"
    Write-Host "==> $service" -ForegroundColor Yellow

    # 1. Monta a imagem no Docker da sua máquina.
    docker build -t $image (Join-Path $root $service)
    Assert-Success "docker build"

    # 2. Copia a imagem para dentro do nó do Kind, que não enxerga as imagens da sua máquina.
    kind load docker-image $image --name bidflow
    Assert-Success "kind load"

    if ($service -eq "config-server") {
        kubectl apply -k (Join-Path $root "k8s/config-server")
    } else {
        # Leva também o que mudou nos manifestos, como o número de réplicas.
        kubectl apply -f (Join-Path $root "k8s/$service") -n bidflow
    }
    Assert-Success "kubectl apply"

    # 3. A tag não mudou, então o Kubernetes não percebe a diferença. O restart cria pods novos.
    kubectl rollout restart "deployment/$service" -n bidflow
    Assert-Success "rollout restart"
    kubectl rollout status "deployment/$service" -n bidflow --timeout=300s
    Assert-Success "rollout status"
}
