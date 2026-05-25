#!/usr/bin/env pwsh

$ErrorActionPreference = "Stop"

$clusterName = "bidflow"

Write-Host "Removing Kubernetes resources..."

# Headlamp via Helm
if (Get-Command helm -ErrorAction SilentlyContinue) {
    try {
        helm uninstall headlamp -n kube-system
    }
    catch {
        Write-Host "Headlamp release not found or already removed."
    }
}

# Remove namespaces
$namespaces = @(
    "bidflow",
    "kafka",
    "ingress-nginx"
)

foreach ($namespace in $namespaces) {
    try {
        kubectl delete namespace $namespace --ignore-not-found=true
    }
    catch {
        Write-Host "Failed to delete namespace '$namespace'."
    }
}

Write-Host "Deleting kind cluster '$clusterName'..."

try {
    kind delete cluster --name $clusterName
}
catch {
    Write-Host "Kind cluster '$clusterName' not found or already removed."
}

Write-Host "Cleanup finished."