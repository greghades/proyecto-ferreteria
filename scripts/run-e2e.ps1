<#
.SYNOPSIS
    Ejecuta la suite de pruebas E2E (Playwright) en Windows y genera reportes HTML, JSON y Markdown.
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [switch]$Headed
)

$ErrorActionPreference = "Stop"

$RootDir = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$E2eDir = Join-Path $RootDir "e2e"
$HealthUrl = "$($BaseUrl.TrimEnd('/'))/api/health"

Write-Host "=== [1/3] Verificando disponibilidad en $HealthUrl ===" -ForegroundColor Cyan
try {
    $resp = Invoke-WebRequest -Uri $HealthUrl -UseBasicParsing -TimeoutSec 5
    if ($resp.StatusCode -ne 200) {
        throw "HTTP $($resp.StatusCode)"
    }
    Write-Host "OK: $HealthUrl respondió 200." -ForegroundColor Green
}
catch {
    throw "La aplicación no respondió 200 OK en $HealthUrl ($_). Levanta el servidor con la BD de pruebas (ferreteria_vm_e2e) antes de ejecutar."
}

if (-not (Test-Path (Join-Path $E2eDir "node_modules"))) {
    throw "Falta instalar dependencias en e2e\. Ejecuta: cd e2e; npm install; npx playwright install chromium"
}

Write-Host "=== [2/3] Ejecutando suite E2E Playwright contra $BaseUrl ===" -ForegroundColor Cyan
Push-Location $E2eDir
$env:PLAYWRIGHT_BASE_URL = $BaseUrl
$testExit = 0
try {
    $argsList = @("playwright", "test")
    if ($Headed) { $argsList += "--headed" }
    & npx @argsList
    $testExit = $LASTEXITCODE
}
finally {
    Pop-Location
}

Write-Host "=== [3/3] Generando reporte Markdown ===" -ForegroundColor Cyan
$ResultsJson = Join-Path $E2eDir "reports\results.json"
if (Test-Path $ResultsJson) {
    $env:PLAYWRIGHT_BASE_URL = $BaseUrl
    & node (Join-Path $E2eDir "scripts\generate-markdown-report.mjs")
}

Write-Host ""
Write-Host "Reportes generados:" -ForegroundColor Green
Write-Host "  - HTML:     $E2eDir\playwright-report\index.html (ver con: cd e2e; npm run report)"
Write-Host "  - Markdown: $E2eDir\reports\reporte-e2e.md"
Write-Host "  - JSON:     $E2eDir\reports\results.json"

exit $testExit
