# Registers Angular dev redirect URIs on Keycloak clients bidflow-web and bidflow-api-gateway.
# Run when login shows "Invalid parameter: redirect_uri".
#
# Usage: .\scripts\keycloak\configure-web-client.ps1

$ErrorActionPreference = "Stop"

$KeycloakUrl = "http://keycloak.local"
$Realm = "bidflow"
$AdminUser = "admin"
$AdminPassword = "admin"

$RedirectUris = @(
  "http://localhost:4200",
  "http://localhost:4200/",
  "http://localhost:4200/*",
  "http://127.0.0.1:4200",
  "http://127.0.0.1:4200/",
  "http://127.0.0.1:4200/*"
)

$WebOrigins = @(
  "http://localhost:4200",
  "http://127.0.0.1:4200",
  "+"
)

$ClientIds = @("bidflow-web", "bidflow-api-gateway")

Write-Host "Getting admin token from $KeycloakUrl ..."
$tokenResponse = Invoke-RestMethod -Method Post -Uri "$KeycloakUrl/realms/master/protocol/openid-connect/token" `
  -ContentType "application/x-www-form-urlencoded" `
  -Body @{
    grant_type = "password"
    client_id  = "admin-cli"
    username   = $AdminUser
    password   = $AdminPassword
  }

$headers = @{ Authorization = "Bearer $($tokenResponse.access_token)" }

foreach ($clientId in $ClientIds) {
  Write-Host "Updating client $clientId ..."
  $clients = Invoke-RestMethod -Headers $headers `
    -Uri "$KeycloakUrl/admin/realms/$Realm/clients?clientId=$clientId"

  if (-not $clients -or $clients.Count -eq 0) {
    Write-Warning "Client $clientId not found in realm $Realm. Import realm or create the client in Admin Console."
    continue
  }

  $internalId = $clients[0].id
  $client = Invoke-RestMethod -Headers $headers `
    -Uri "$KeycloakUrl/admin/realms/$Realm/clients/$internalId"

  $mergedRedirects = @($client.redirectUris + $RedirectUris | Select-Object -Unique)
  $mergedOrigins = @($client.webOrigins + $WebOrigins | Select-Object -Unique)

  $client.redirectUris = $mergedRedirects
  $client.webOrigins = $mergedOrigins
  $client.publicClient = $true
  $client.standardFlowEnabled = $true
  $client.directAccessGrantsEnabled = $true

  $payload = $client | ConvertTo-Json -Depth 20 | ConvertFrom-Json
  $payload.directAccessGrantsEnabled = $true
  if ($clientId -eq "bidflow-web") {
    if (-not $payload.attributes) {
      $payload | Add-Member -NotePropertyName attributes -NotePropertyValue ([ordered]@{})
    }
    $payload.attributes."pkce.code.challenge.method" = "S256"
  }

  $body = $payload | ConvertTo-Json -Depth 20
  Invoke-RestMethod -Method Put -Headers $headers `
    -Uri "$KeycloakUrl/admin/realms/$Realm/clients/$internalId" `
    -ContentType "application/json" `
    -Body $body | Out-Null

  Write-Host "  redirectUris: $($mergedRedirects -join ', ')"
}

Write-Host "Done. Retry sign-in at http://localhost:4200"
