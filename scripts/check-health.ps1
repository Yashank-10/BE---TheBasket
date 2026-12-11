# Shows UP or DOWN for the four TheBasket apps. Read only.
$apps = @(
  @{ Name = "Eureka";    Port = 8761 },
  @{ Name = "Order";     Port = 8081 },
  @{ Name = "Inventory"; Port = 8082 },
  @{ Name = "Gateway";   Port = 8090 }
)
foreach ($a in $apps) {
  try {
    $s = (Invoke-RestMethod "http://localhost:$($a.Port)/actuator/health/readiness" -TimeoutSec 3).status
  } catch { $s = "DOWN" }
  "{0,-10} {1,-6} {2}" -f $a.Name, $a.Port, $s
}
