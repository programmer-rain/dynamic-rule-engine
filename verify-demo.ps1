param(
    [string]$BaseUrl = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"

Write-Host "1/4 Checking metadata..."
$meta = Invoke-RestMethod -Uri "$BaseUrl/api/meta?scene=MARKETING"
if ($meta.Count -eq 0) { throw "No field metadata returned." }

Write-Host "2/4 Checking seeded rules..."
$rules = Invoke-RestMethod -Uri "$BaseUrl/api/rules"
if ($rules.Count -lt 3) { throw "Expected at least three teaching rules." }

$facts = @{
    "order.amount" = 8000
    "order.count30d" = 5
    "order.channel" = "APP"
    "user.level" = "GOLD"
    "user.riskScore" = 35
    "user.isVip" = $true
    "user.city" = "BJ"
    "user.tags" = @("new_user", "active")
}

$jsonHeaders = @{ "Content-Type" = "application/json" }

Write-Host "3/4 Running read-only dry-run..."
$dryRunBody = @{ root = $rules[0].root; facts = $facts } | ConvertTo-Json -Depth 100
$dryRun = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/rules/dry-run" -Headers $jsonHeaders -Body $dryRunBody
if ($null -eq $dryRun.traces) { throw "Dry-run did not return node traces." }

Write-Host "4/4 Running simulated business execution..."
$bizNo = "SMOKE_" + [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$executeBody = @{
    sceneCode = "MARKETING"
    bizNo = $bizNo
    userId = 1001
    facts = $facts
} | ConvertTo-Json -Depth 100
$result = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/rules/execute" -Headers $jsonHeaders -Body $executeBody
if ($result.bizNo -ne $bizNo) { throw "Execution returned an unexpected bizNo." }

$logs = Invoke-RestMethod -Uri "$BaseUrl/api/traces?limit=5"
if ($logs.Count -eq 0) { throw "Execution log was not persisted." }

Write-Host "PASS: metadata=$($meta.Count), rules=$($rules.Count), dryRunNodes=$($dryRun.traces.PSObject.Properties.Count), executionHit=$($result.hit)"
