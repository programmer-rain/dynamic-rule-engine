$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$Backend = Join-Path $Root "backend"
$Frontend = Join-Path $Root "frontend"

if (-not (Test-Path (Join-Path $Frontend "node_modules"))) {
    Write-Host "Installing frontend dependencies..."
    Push-Location $Frontend
    npm install
    Pop-Location
}

Write-Host "Starting backend on http://localhost:8080"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "Set-Location '$Backend'; mvn spring-boot:run"

Write-Host "Starting frontend on http://localhost"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "Set-Location '$Frontend'; npm run dev"

Write-Host "Demo is starting. Open http://localhost after both services are ready."
