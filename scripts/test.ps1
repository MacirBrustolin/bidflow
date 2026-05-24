$body = @{
  grant_type = "password"
  client_id  = "bidflow-api-gateway"
  username   = "admin1"
  password   = "password"
}
$t = (Invoke-RestMethod -Method Post `
  -Uri "http://keycloak.local/realms/bidflow/protocol/openid-connect/token" `
  -ContentType "application/x-www-form-urlencoded" -Body $body).access_token
$h = @{ Authorization = "Bearer $t" }
Invoke-RestMethod http://api.local/api/me -Headers $h

Invoke-RestMethod -Method Post -Uri http://api.local/api/auctions -Headers $h `
  -ContentType "application/json" `
  -Body '{"title":"Vintage watch","description":"Test","startingPrice":100}'