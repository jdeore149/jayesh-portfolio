$ErrorActionPreference = "Stop"

$ProjectDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ProjectDir

if (-not (Test-Path "out")) {
    New-Item -ItemType Directory -Path "out" | Out-Null
}

Write-Host "Compiling Java portfolio server..." -ForegroundColor Cyan
javac -d out src\com\jayesh\portfolio\*.java
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

$Port = if ($args.Count -gt 0) { $args[0] } else { "8080" }
Write-Host "Starting server on http://localhost:$Port ..." -ForegroundColor Green
java -cp out com.jayesh.portfolio.PortfolioServer $Port
