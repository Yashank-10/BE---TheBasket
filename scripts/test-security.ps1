# Live security check for TheBasket. Needs: docker compose up -d, and all four services running.
# It logs in to Keycloak as each demo user and calls the real APIs, then prints PASS / FAIL per check.
# Side effects: creates 2 small demo orders (customer1) and changes no stock levels (reservations use KB-100 x1).
# Run:  powershell -File scripts\test-security.ps1
$ErrorActionPreference = 'Stop'
$kc      = 'http://localhost:8180/realms/fulfillment/protocol/openid-connect/token'
$gateway = 'http://localhost:8080'
$order   = 'http://localhost:8081'
$inv     = 'http://localhost:8082'
$script:pass = 0; $script:fail = 0

function Get-Token($user, $password) {
    (Invoke-RestMethod $kc -Method Post -Body @{ grant_type = 'password'; client_id = 'thebasket-postman'; username = $user; password = $password }).access_token
}
function Get-ServiceToken() {
    # Local development secret from keycloak/fulfillment-realm.json
    (Invoke-RestMethod $kc -Method Post -Body @{ grant_type = 'client_credentials'; client_id = 'order-service'; client_secret = 'order-service-local-secret' }).access_token
}
function Read-Claims($jwt) {
    $p = $jwt.Split('.')[1].Replace('-', '+').Replace('_', '/'); while ($p.Length % 4) { $p += '=' }
    [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($p)) | ConvertFrom-Json
}
# Calls an API and returns status code + parsed body (never throws on 4xx/5xx).
function Call($method, $url, $token, $body, $headers) {
    $h = @{}; if ($headers) { $headers.GetEnumerator() | ForEach-Object { $h[$_.Key] = $_.Value } }
    if ($token) { $h['Authorization'] = "Bearer $token" }
    try {
        $r = Invoke-WebRequest -Uri $url -Method $method -Headers $h -Body $body -ContentType 'application/json' -UseBasicParsing -TimeoutSec 30
        $code = [int]$r.StatusCode; $text = [string]$r.Content
    } catch {
        if (-not $_.Exception.Response) { throw }
        $code = [int]$_.Exception.Response.StatusCode; $text = [string]$_.ErrorDetails.Message
        if (-not $text) {   # Windows PowerShell 5.1 sometimes drops the error body: read it from the stream
            try { $s = $_.Exception.Response.GetResponseStream(); $s.Position = 0; $text = (New-Object IO.StreamReader($s)).ReadToEnd() } catch { }
        }
    }
    $json = $null; try { $json = $text | ConvertFrom-Json } catch { }
    [pscustomobject]@{ Code = $code; Body = $json; Text = $text }
}
function Check($name, $ok, $detail) {
    if ($ok) { $script:pass++; Write-Host ("PASS  {0}" -f $name) -ForegroundColor Green }
    else { $script:fail++; Write-Host ("FAIL  {0}   ({1})" -f $name, $detail) -ForegroundColor Red }
}

Write-Host "`n== 1. Keycloak issues the right tokens ==" -ForegroundColor Cyan
$c1 = Get-Token 'customer1' 'customer1pass'; $c2 = Get-Token 'customer2' 'customer2pass'
$wh = Get-Token 'warehouse1' 'warehouse1pass'; $op = Get-Token 'operations1' 'operations1pass'; $svc = Get-ServiceToken
foreach ($t in @(@('customer1', $c1, 'CUSTOMER'), @('customer2', $c2, 'CUSTOMER'), @('warehouse1', $wh, 'WAREHOUSE'),
                 @('operations1', $op, 'OPERATIONS'), @('order-service (service account)', $svc, 'ORDER_SERVICE'))) {
    $cl = Read-Claims $t[1]
    Check "$($t[0]) token has role $($t[2]) and audience thebasket-api" `
        (($cl.realm_access.roles -contains $t[2]) -and ($cl.aud -contains 'thebasket-api')) "roles=$($cl.realm_access.roles) aud=$($cl.aud)"
}
$cust1Id = (Read-Claims $c1).sub
$bad = 0
try { Invoke-RestMethod $kc -Method Post -Body @{ grant_type = 'password'; client_id = 'thebasket-postman'; username = 'customer1'; password = 'wrong' } | Out-Null }
catch { $bad = [int]$_.Exception.Response.StatusCode }
Check 'wrong password is refused by Keycloak (HTTP 400 invalid_grant)' ($bad -eq 400) "HTTP $bad"

Write-Host "`n== 2. Public endpoints stay open ==" -ForegroundColor Cyan
foreach ($p in @($gateway, $order, $inv)) {
    $r = Call 'GET' "$p/actuator/health/readiness" $null; Check "health check at $p needs no token" ($r.Code -eq 200) "HTTP $($r.Code)"
}

Write-Host "`n== 3. Gateway: authentication (who are you?) ==" -ForegroundColor Cyan
$r = Call 'GET' "$gateway/api/orders" $null; Check 'no token -> 401' ($r.Code -eq 401 -and $r.Body.code -eq 'UNAUTHENTICATED') "HTTP $($r.Code) $($r.Text)"
$r = Call 'GET' "$gateway/api/orders" 'not.a.token'; Check 'garbage token -> 401' ($r.Code -eq 401) "HTTP $($r.Code)"
$parts = $c1.Split('.'); $sig = $parts[2]; $flip = if ($sig[0] -eq 'A') { 'B' } else { 'A' }
$tampered = "$($parts[0]).$($parts[1]).$flip$($sig.Substring(1))"
$r = Call 'GET' "$gateway/api/orders" $tampered; Check 'token with a tampered signature -> 401' ($r.Code -eq 401) "HTTP $($r.Code)"
$r = Call 'GET' "$gateway/api/inventory/KB-100" $null; Check 'inventory without token -> 401' ($r.Code -eq 401) "HTTP $($r.Code)"

Write-Host "`n== 4. Gateway: authorization (are you allowed?) ==" -ForegroundColor Cyan
$r = Call 'GET' "$gateway/api/orders" $wh; Check 'warehouse staff on /api/orders -> 403' ($r.Code -eq 403 -and $r.Body.code -eq 'FORBIDDEN') "HTTP $($r.Code)"
$r = Call 'GET' "$gateway/api/orders" $svc; Check 'service token on /api/orders -> 403' ($r.Code -eq 403) "HTTP $($r.Code)"
$r = Call 'GET' "$gateway/api/inventory/KB-100" $c1; Check 'customer can look at stock -> 200' ($r.Code -eq 200) "HTTP $($r.Code)"
$r = Call 'POST' "$gateway/api/inventory/KB-100/replenishments" $c1 '{"quantity":1}'; Check 'customer cannot add stock -> 403' ($r.Code -eq 403) "HTTP $($r.Code)"
$r = Call 'POST' "$gateway/api/inventory/NOPE-1/replenishments" $wh '{"quantity":1}'; Check 'warehouse may add stock (unknown SKU: 404 = allowed, nothing changed)' ($r.Code -eq 404) "HTTP $($r.Code)"
$r = Call 'POST' "$gateway/api/inventory/NOPE-1/replenishments" $op '{"quantity":1}'; Check 'operations may add stock (unknown SKU: 404 = allowed, nothing changed)' ($r.Code -eq 404) "HTTP $($r.Code)"
$r = Call 'GET' "$gateway/internal/reservations/11111111-1111-1111-1111-111111111111" $c1; Check '/internal through the gateway, valid customer token -> 403' ($r.Code -eq 403) "HTTP $($r.Code)"
$r = Call 'GET' "$gateway/internal/reservations/11111111-1111-1111-1111-111111111111" $null; Check '/internal through the gateway, no token -> 401' ($r.Code -eq 401) "HTTP $($r.Code)"

Write-Host "`n== 5. Orders belong to the token, not to a header ==" -ForegroundColor Cyan
$r = Call 'POST' "$gateway/api/orders" $c1 '{"sku":"KB-100","quantity":1}' @{ 'X-Customer-Id' = 'mallory' }
Check 'customer1 creates an order through the gateway -> 201 CONFIRMED (gateway -> order -> inventory with service token)' ($r.Code -eq 201 -and $r.Body.status -eq 'CONFIRMED') "HTTP $($r.Code) $($r.Text)"
$orderId = $r.Body.id
$r = Call 'GET' "$gateway/api/orders/$orderId" $c1; Check 'customer1 reads own order -> 200' ($r.Code -eq 200) "HTTP $($r.Code)"
$r = Call 'GET' "$gateway/api/orders/$orderId" $c2; Check "customer2 cannot read customer1's order -> 404" ($r.Code -eq 404) "HTTP $($r.Code)"
$r = Call 'GET' "$gateway/api/orders/$orderId" $c2 $null @{ 'X-Customer-Id' = $cust1Id }; Check 'customer2 pretending to be customer1 with X-Customer-Id -> still 404' ($r.Code -eq 404) "HTTP $($r.Code)"
$r = Call 'GET' "$gateway/api/orders?page=0&size=50" $c2; Check "customer2's list does not contain customer1's order" ($r.Code -eq 200 -and -not ($r.Text -like "*$orderId*")) "HTTP $($r.Code)"
$r = Call 'GET' "$gateway/api/orders?page=0&size=50" $c1; Check "customer1's list contains the new order" ($r.Code -eq 200 -and ($r.Text -like "*$orderId*")) "HTTP $($r.Code)"

Write-Host "`n== 6. Services are protected even without the gateway (defence in depth) ==" -ForegroundColor Cyan
$r = Call 'GET' "$order/api/orders" $null; Check 'order-service direct, no token -> 401' ($r.Code -eq 401) "HTTP $($r.Code)"
$r = Call 'GET' "$order/api/orders" $wh; Check 'order-service direct, warehouse token -> 403' ($r.Code -eq 403) "HTTP $($r.Code)"
$r = Call 'GET' "$inv/api/inventory/KB-100" $null; Check 'inventory-service direct, no token -> 401' ($r.Code -eq 401) "HTTP $($r.Code)"
$rid = [guid]::NewGuid()
$r = Call 'PUT' "$inv/internal/reservations/$rid" $null '{"sku":"NOPE-1","quantity":1}'; Check 'reserve stock with no token -> 401' ($r.Code -eq 401) "HTTP $($r.Code)"
$r = Call 'PUT' "$inv/internal/reservations/$rid" $c1 '{"sku":"NOPE-1","quantity":1}'; Check 'reserve stock with a customer token -> 403' ($r.Code -eq 403) "HTTP $($r.Code)"
$r = Call 'PUT' "$inv/internal/reservations/$rid" $op '{"sku":"NOPE-1","quantity":1}'; Check 'reserve stock with an operations token -> 403' ($r.Code -eq 403) "HTTP $($r.Code)"
$r = Call 'PUT' "$inv/internal/reservations/$rid" $svc '{"sku":"NOPE-1","quantity":1}'; Check 'reserve stock with the order-service token -> allowed (404 SKU_NOT_FOUND)' ($r.Code -eq 404 -and $r.Body.code -eq 'SKU_NOT_FOUND') "HTTP $($r.Code) $($r.Text)"

Write-Host ("`nResult: {0} passed, {1} failed" -f $script:pass, $script:fail) -ForegroundColor $(if ($script:fail -eq 0) { 'Green' } else { 'Red' })
exit $(if ($script:fail -eq 0) { 0 } else { 1 })
