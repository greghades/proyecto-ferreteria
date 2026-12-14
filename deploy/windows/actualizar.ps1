#Requires -RunAsAdministrator
<#
.SYNOPSIS
    Actualizador atómico de 1 paso para Ferretería V&M con respaldo preventivo y rollback automático.
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$NewJarPath,
    [string]$InstallDir = "C:\FerreteriaVM"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $NewJarPath)) {
    throw "No existe el nuevo archivo JAR en: $NewJarPath"
}

$EnvFile = Join-Path $InstallDir "config\ferreteria.env"
if (-not (Test-Path $EnvFile)) {
    throw "No se encontró la configuración existente en $EnvFile"
}

$EnvMap = @{}
foreach ($line in Get-Content $EnvFile -Encoding UTF8) {
    if ($line -match "^\s*([^#=]+?)\s*=\s*(.+?)\s*$") {
        $EnvMap[$matches[1]] = $matches[2]
    }
}

$Port = if ($EnvMap["SERVER_PORT"]) { [int]$EnvMap["SERVER_PORT"] } else { 8080 }
$AppDir = Join-Path $InstallDir "app"
$CurrentJar = Join-Path $AppDir "ferreteria-vm.jar"
$BackupJar = Join-Path $AppDir "ferreteria-vm.jar.bak"
$WinSwExe = Join-Path $AppDir "FerreteriaVM.exe"
$BackupsDir = Join-Path $InstallDir "backups"
New-Item -ItemType Directory -Path $BackupsDir -Force | Out-Null

# 1. Respaldo preventivo de base de datos (pg_dump)
$Timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$PgDump = @(
    "C:\Program Files\PostgreSQL\16\bin\pg_dump.exe",
    "C:\Program Files\PostgreSQL\17\bin\pg_dump.exe",
    "C:\Program Files\PostgreSQL\15\bin\pg_dump.exe"
) | Where-Object { Test-Path $_ } | Select-Object -First 1

if ($PgDump -and $EnvMap["DB_USER"]) {
    $DumpFile = Join-Path $BackupsDir "pre-update-$Timestamp.dump"
    Write-Host "Creando respaldo preventivo de BD en $DumpFile..." -ForegroundColor Cyan
    $env:PGPASSWORD = $EnvMap["DB_PASSWORD"]
    try {
        & $PgDump -h localhost -U $EnvMap["DB_USER"] -Fc -f $DumpFile "ferreteria_vm"
    }
    catch {
        Write-Warning "No se pudo ejecutar pg_dump preventivo: $_"
    }
    finally {
        Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    }
}

# 2. Detener servicio
Write-Host "Deteniendo servicio FerreteriaVM..." -ForegroundColor Cyan
$svc = Get-Service -Name "FerreteriaVM" -ErrorAction SilentlyContinue
if ($svc -and $svc.Status -eq "Running") {
    & $WinSwExe stop
    Start-Sleep -Seconds 3
}

# 3. Guardar .bak y reemplazar JAR
if (Test-Path $CurrentJar) {
    Copy-Item $CurrentJar $BackupJar -Force
}
Copy-Item $NewJarPath $CurrentJar -Force

# 4. Iniciar servicio y verificar /api/health
Write-Host "Iniciando servicio con nueva versión..." -ForegroundColor Cyan
& $WinSwExe start

$HealthUrl = "http://127.0.0.1:$Port/api/health"
$Healthy = $false
for ($i = 0; $i -lt 23; $i++) {
    try {
        $resp = Invoke-WebRequest -Uri $HealthUrl -UseBasicParsing -TimeoutSec 2
        if ($resp.StatusCode -eq 200) {
            $Healthy = $true
            break
        }
    }
    catch {
        Start-Sleep -Seconds 2
    }
}

if ($Healthy) {
    Write-Host "Actualización completada exitosamente (200 OK en $HealthUrl). Configuración intacta." -ForegroundColor Green
    exit 0
}

# 5. Rollback automático
Write-Warning "La nueva versión no respondió en /api/health. Ejecutando rollback automático..."
try {
    & $WinSwExe stop
    Start-Sleep -Seconds 2
} catch {}

if (Test-Path $BackupJar) {
    Copy-Item $BackupJar $CurrentJar -Force
    & $WinSwExe start
}

throw "Actualización fallida: se restauró la versión anterior. Revisa los logs en $InstallDir\logs"
