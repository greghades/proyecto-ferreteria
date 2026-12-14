#Requires -RunAsAdministrator
<#
.SYNOPSIS
    Instalador nativo de Ferretería V&M para Windows 10/11 (LAN, sin Docker).
#>
param(
    [string]$InstallDir = "C:\FerreteriaVM",
    [int]$Port = 8080,
    [string]$DbName = "ferreteria_vm",
    [string]$DbUser = "ferreteria",
    [string]$DbPassword = "",
    [switch]$SkipDbSetup
)

$ErrorActionPreference = "Stop"

function New-RandomSecret {
    $bytes = New-Object byte[] 48
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    return [Convert]::ToBase64String($bytes)
}

function Find-PostgresBin {
    $candidates = @(
        "C:\Program Files\PostgreSQL\16\bin",
        "C:\Program Files\PostgreSQL\17\bin",
        "C:\Program Files\PostgreSQL\15\bin"
    )
    foreach ($dir in $candidates) {
        if (Test-Path (Join-Path $dir "psql.exe")) { return $dir }
    }
    $cmd = Get-Command psql.exe -ErrorAction SilentlyContinue
    if ($cmd) { return Split-Path $cmd.Source -Parent }
    return $null
}

function Set-ServiceXmlConfig {
    param(
        [string]$XmlPath,
        [string]$JavaExe,
        [string]$EnvFile
    )
    [xml]$xml = Get-Content $XmlPath -Encoding UTF8
    $xml.service.executable = $JavaExe
    $xml.service.workingdirectory = (Join-Path $InstallDir "app")
    $xml.service.arguments = "-Xms256m -Xmx768m -Dfile.encoding=UTF-8 -jar `"$InstallDir\app\ferreteria-vm.jar`""
    $xml.service.logpath = (Join-Path $InstallDir "logs")

    # Limpiar <env> previos y cargar desde ferreteria.env
    $existingEnvs = $xml.service.SelectNodes("env")
    foreach ($node in $existingEnvs) {
        [void]$xml.service.RemoveChild($node)
    }
    foreach ($line in Get-Content $EnvFile -Encoding UTF8) {
        $trimmed = $line.Trim()
        if (-not $trimmed -or $trimmed.StartsWith("#")) { continue }
        $idx = $trimmed.IndexOf("=")
        if ($idx -le 0) { continue }
        $k = $trimmed.Substring(0, $idx).Trim()
        $v = $trimmed.Substring($idx + 1).Trim()
        $envNode = $xml.CreateElement("env")
        $envNode.SetAttribute("name", $k)
        $envNode.SetAttribute("value", $v)
        [void]$xml.service.AppendChild($envNode)
    }
    $xml.Save($XmlPath)
}

Write-Host "=== Instalando Ferretería V&M en $InstallDir ===" -ForegroundColor Cyan

# 1. Crear estructura estándar
foreach ($sub in @("app", "config", "logs", "backups")) {
    New-Item -ItemType Directory -Path (Join-Path $InstallDir $sub) -Force | Out-Null
}

# 2. Copiar artefactos de la app
$SourceAppDir = Join-Path $PSScriptRoot "app"
$TargetAppDir = Join-Path $InstallDir "app"
Copy-Item (Join-Path $SourceAppDir "ferreteria-vm.jar") (Join-Path $TargetAppDir "ferreteria-vm.jar") -Force
Copy-Item (Join-Path $SourceAppDir "FerreteriaVM.xml") (Join-Path $TargetAppDir "FerreteriaVM.xml") -Force

if (Test-Path (Join-Path $SourceAppDir "ferreteria-vm.ico")) {
    Copy-Item (Join-Path $SourceAppDir "ferreteria-vm.ico") (Join-Path $TargetAppDir "ferreteria-vm.ico") -Force
}
if (Test-Path (Join-Path $SourceAppDir "FerreteriaVM.exe")) {
    Copy-Item (Join-Path $SourceAppDir "FerreteriaVM.exe") (Join-Path $TargetAppDir "FerreteriaVM.exe") -Force
}
if (Test-Path (Join-Path $PSScriptRoot "runtime\jre")) {
    $TargetJre = Join-Path $InstallDir "runtime\jre"
    New-Item -ItemType Directory -Path $TargetJre -Force | Out-Null
    Copy-Item (Join-Path $PSScriptRoot "runtime\jre\*") $TargetJre -Recurse -Force
}

$WinSwExe = Join-Path $TargetAppDir "FerreteriaVM.exe"
if (-not (Test-Path $WinSwExe)) {
    throw "Falta $WinSwExe (WinSW-x64.exe renombrado a FerreteriaVM.exe). Consulta instalacion-windows-lan.md."
}

# 3. Resolver Java 21 (JRE portable o global)
$PortableJava = Join-Path $InstallDir "runtime\jre\bin\java.exe"
if (Test-Path $PortableJava) {
    $JavaExe = $PortableJava
}
else {
    $JavaCmd = Get-Command java.exe -ErrorAction SilentlyContinue
    if (-not $JavaCmd) {
        throw "No se encontró Java 21 ni en $PortableJava ni en el PATH del sistema."
    }
    $JavaExe = $JavaCmd.Source
}
Write-Host "Usando Java: $JavaExe"

# 4. Generar config\ferreteria.env sin sobrescribir si ya existe
$EnvFile = Join-Path $InstallDir "config\ferreteria.env"
if (-not (Test-Path $EnvFile)) {
    if (-not $DbPassword) {
        $DbPassword = -join ((48..57) + (65..90) + (97..122) | Get-Random -Count 20 | ForEach-Object { [char]$_ })
    }
    $JwtSecret = New-RandomSecret
    @"
SERVER_PORT=$Port
SERVER_ADDRESS=0.0.0.0
DB_URL=jdbc:postgresql://localhost:5432/$DbName
DB_USER=$DbUser
DB_PASSWORD=$DbPassword
APP_JWT_SECRET=$JwtSecret
APP_JWT_EXPIRATION_SECONDS=43200
APP_BCV_URL=https://ve.dolarapi.com/v1/dolares/oficial
APP_BCV_TIMEOUT_MS=4000
APP_BCV_SYNC_ON_STARTUP=true
APP_BCV_AUTO_SYNC_COOLDOWN_SECONDS=300
"@ | Set-Content -Path $EnvFile -Encoding UTF8
    Write-Host "Archivo de configuración creado en $EnvFile" -ForegroundColor Green
}
else {
    Write-Host "Conservando configuración existente en $EnvFile" -ForegroundColor Yellow
}

# 5. Configurar base de datos en PostgreSQL 16 (si no se omite)
if (-not $SkipDbSetup) {
    $PgBin = Find-PostgresBin
    if ($PgBin) {
        $EnvMap = @{}
        foreach ($line in Get-Content $EnvFile -Encoding UTF8) {
            if ($line -match "^\s*([^#=]+?)\s*=\s*(.+?)\s*$") {
                $EnvMap[$matches[1]] = $matches[2]
            }
        }
        $EffectivePass = $EnvMap["DB_PASSWORD"]
        $Psql = Join-Path $PgBin "psql.exe"
        Write-Host "Verificando usuario y base de datos en PostgreSQL..."
        try {
            & $Psql -U postgres -tAc "SELECT 1 FROM pg_roles WHERE rolname='$DbUser'" | Out-Null
            $roleExists = & $Psql -U postgres -tAc "SELECT 1 FROM pg_roles WHERE rolname='$DbUser'"
            if ($roleExists -notmatch "1") {
                & $Psql -U postgres -c "CREATE USER $DbUser WITH PASSWORD '$EffectivePass';"
            }
            $dbExists = & $Psql -U postgres -tAc "SELECT 1 FROM pg_database WHERE datname='$DbName'"
            if ($dbExists -notmatch "1") {
                & $Psql -U postgres -c "CREATE DATABASE $DbName OWNER $DbUser;"
            }
        }
        catch {
            Write-Warning "No se pudo configurar automáticamente PostgreSQL con usuario 'postgres' sin contraseña. Asegúrate de crear la BD '$DbName' y usuario '$DbUser' manualmente."
        }
    }
    else {
        Write-Warning "No se detectó psql.exe en rutas estándar. Verifica que PostgreSQL 16 esté instalado y la BD '$DbName' creada."
    }
}

# 6. Sincronizar FerreteriaVM.xml e instalar/iniciar el servicio Windows
$XmlPath = Join-Path $TargetAppDir "FerreteriaVM.xml"
Set-ServiceXmlConfig -XmlPath $XmlPath -JavaExe $JavaExe -EnvFile $EnvFile

$existingSvc = Get-Service -Name "FerreteriaVM" -ErrorAction SilentlyContinue
if ($existingSvc) {
    if ($existingSvc.Status -eq "Running") {
        Write-Host "Deteniendo servicio existente..."
        & $WinSwExe stop
    }
    & $WinSwExe uninstall | Out-Null
}

Write-Host "Registrando servicio Windows FerreteriaVM..."
& $WinSwExe install
& $WinSwExe start

# 7. Verificar /api/health
$HealthUrl = "http://127.0.0.1:$Port/api/health"
$Healthy = $false
Write-Host "Esperando a que la aplicación responda en $HealthUrl..."
for ($i = 0; $i -lt 30; $i++) {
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

if (-not $Healthy) {
    Write-Warning "El servicio tardó más de lo esperado en responder. Revisa los logs en $InstallDir\logs"
}
else {
    Write-Host "Servicio Ferretería V&M operativo (200 OK)." -ForegroundColor Green
}

# 8. Regla de Firewall solo para red Privada (LAN)
$RuleName = "FerreteriaVM-LAN-$Port"
if (-not (Get-NetFirewallRule -DisplayName $RuleName -ErrorAction SilentlyContinue)) {
    New-NetFirewallRule -DisplayName $RuleName -Direction Inbound -Protocol TCP -LocalPort $Port -Profile Private -Action Allow | Out-Null
    Write-Host "Regla de Firewall creada para puerto $Port (solo perfil Privado/LAN)."
}

# 9. Acceso directo en Escritorio
$CrearAcceso = Join-Path $PSScriptRoot "crear-acceso-lan.ps1"
if (Test-Path $CrearAcceso) {
    & $CrearAcceso -ServerHost "localhost" -Port $Port -IconPath (Join-Path $TargetAppDir "ferreteria-vm.ico")
}

$LanIp = (Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.InterfaceAlias -notmatch "Loopback" -and $_.IPAddress -notmatch "^169\.254" } | Select-Object -First 1).IPAddress
Write-Host ""
Write-Host "=== Instalación completada ===" -ForegroundColor Green
Write-Host "Acceso local: http://localhost:$Port"
if ($LanIp) {
    Write-Host "Acceso desde otros equipos LAN: http://${LanIp}:$Port" -ForegroundColor Cyan
}
