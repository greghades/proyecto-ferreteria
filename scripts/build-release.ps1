$ErrorActionPreference = "Stop"

$RootDir = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$FrontendDir = Join-Path $RootDir "frontend"
$BackendDir = Join-Path $RootDir "backend"
$StaticDir = Join-Path $BackendDir "src\main\resources\static"
$ReleaseDir = Join-Path $RootDir "dist\FerreteriaVM-Release"

Write-Host "=== [1/4] Compilando Frontend SPA standalone ===" -ForegroundColor Cyan
Push-Location $FrontendDir
try {
    $env:STANDALONE_SPA = "1"
    npx vite build
    if ($LASTEXITCODE -ne 0) { throw "Error compilando el frontend SPA" }
}
finally {
    Remove-Item Env:STANDALONE_SPA -ErrorAction SilentlyContinue
    Pop-Location
}

Write-Host "=== [2/4] Copiando activos estaticos hacia Spring Boot ===" -ForegroundColor Cyan
if (Test-Path $StaticDir) { Remove-Item $StaticDir -Recurse -Force }
New-Item -ItemType Directory -Path $StaticDir -Force | Out-Null
Copy-Item -Path (Join-Path $FrontendDir "dist\client\*") -Destination $StaticDir -Recurse -Force

$IndexPath = Join-Path $StaticDir "index.html"
$ShellPath = Join-Path $StaticDir "_shell.html"
if (-not (Test-Path $IndexPath)) {
    if (Test-Path $ShellPath) {
        Move-Item -Path $ShellPath -Destination $IndexPath -Force
    }
    else {
        throw "No se encontro index.html ni _shell.html en $FrontendDir\dist\client"
    }
}

Write-Host "=== [3/4] Empaquetando Single-JAR ejecutable (Spring Boot) ===" -ForegroundColor Cyan
Push-Location $BackendDir
try {
    mvn -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw "Error empaquetando el backend Maven" }
}
finally {
    Pop-Location
}

$JarItem = Get-ChildItem -Path (Join-Path $BackendDir "target") -Filter "ferreteria-vm-api-*.jar" |
    Where-Object { $_.Name -notlike "*.original" } |
    Select-Object -First 1

if (-not $JarItem) {
    throw "No se encontro el JAR ejecutable en $BackendDir\target"
}

Write-Host "=== [4/4] Ensamblando paquete portable en $ReleaseDir ===" -ForegroundColor Cyan
if (Test-Path $ReleaseDir) { Remove-Item $ReleaseDir -Recurse -Force }
New-Item -ItemType Directory -Path (Join-Path $ReleaseDir "app") -Force | Out-Null
New-Item -ItemType Directory -Path (Join-Path $ReleaseDir "config") -Force | Out-Null
New-Item -ItemType Directory -Path (Join-Path $ReleaseDir "logs") -Force | Out-Null
New-Item -ItemType Directory -Path (Join-Path $ReleaseDir "backups") -Force | Out-Null

Copy-Item $JarItem.FullName (Join-Path $ReleaseDir "app\ferreteria-vm.jar") -Force
Copy-Item (Join-Path $RootDir "deploy\windows\FerreteriaVM.xml") (Join-Path $ReleaseDir "app\FerreteriaVM.xml") -Force
Copy-Item (Join-Path $RootDir "deploy\windows\ferreteria.env.example") (Join-Path $ReleaseDir "config\ferreteria.env.example") -Force
Copy-Item (Join-Path $RootDir "deploy\windows\Asistente-Instalacion.bat") (Join-Path $ReleaseDir "Asistente-Instalacion.bat") -Force
Copy-Item (Join-Path $RootDir "deploy\windows\asistente.ps1") (Join-Path $ReleaseDir "asistente.ps1") -Force
Copy-Item (Join-Path $RootDir "deploy\windows\instalar.ps1") (Join-Path $ReleaseDir "instalar.ps1") -Force
Copy-Item (Join-Path $RootDir "deploy\windows\actualizar.ps1") (Join-Path $ReleaseDir "actualizar.ps1") -Force
Copy-Item (Join-Path $RootDir "deploy\windows\desinstalar.ps1") (Join-Path $ReleaseDir "desinstalar.ps1") -Force
Copy-Item (Join-Path $RootDir "deploy\windows\crear-acceso-lan.ps1") (Join-Path $ReleaseDir "crear-acceso-lan.ps1") -Force
Copy-Item (Join-Path $RootDir "docs\instalacion-windows-lan.md") (Join-Path $ReleaseDir "instalacion-windows-lan.md") -Force

$FaviconSrc = Join-Path $FrontendDir "public\favicon.ico"
if (Test-Path $FaviconSrc) {
    Copy-Item $FaviconSrc (Join-Path $ReleaseDir "app\ferreteria-vm.ico") -Force
}

$VendorWinSw = Join-Path $RootDir "vendor\WinSW-x64.exe"
if (Test-Path $VendorWinSw) {
    Copy-Item $VendorWinSw (Join-Path $ReleaseDir "app\FerreteriaVM.exe") -Force
}
$VendorJre = Join-Path $RootDir "vendor\jre"
if (Test-Path $VendorJre) {
    New-Item -ItemType Directory -Path (Join-Path $ReleaseDir "runtime\jre") -Force | Out-Null
    Copy-Item (Join-Path $VendorJre "*") (Join-Path $ReleaseDir "runtime\jre") -Recurse -Force
}

Write-Host "Release listo en: $ReleaseDir" -ForegroundColor Green
