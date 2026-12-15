<#
.SYNOPSIS
    Asistente interactivo de instalación, acceso LAN, actualización y respaldo para Ferretería V&M (Windows).
#>
param(
    [ValidateSet("Menu", "InstallServer", "InstallClient", "UpdateApp", "BackupDb", "CheckStatus")]
    [string]$Action = "Menu"
)

$ErrorActionPreference = "Stop"

function Test-IsAdmin {
    $principal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
    return $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

function Invoke-ElevatedAction {
    param([string]$TargetAction)
    Write-Host ""
    Write-Host "Esta opción requiere permisos de Administrador. Solicitando elevación..." -ForegroundColor Yellow
    $argList = @(
        "-NoProfile",
        "-ExecutionPolicy", "Bypass",
        "-File", "`"$PSCommandPath`"",
        "-Action", $TargetAction
    )
    Start-Process -FilePath "powershell.exe" -ArgumentList $argList -Verb RunAs -Wait
}

function Read-Default {
    param(
        [string]$Prompt,
        [string]$DefaultValue = ""
    )
    if ($DefaultValue) {
        $val = Read-Host "$Prompt [$DefaultValue]"
        if ([string]::IsNullOrWhiteSpace($val)) { return $DefaultValue }
        return $val.Trim()
    }
    $val = Read-Host $Prompt
    return $val.Trim()
}

function Read-SecretPlain {
    param([string]$Prompt)
    $sec = Read-Host $Prompt -AsSecureString
    if ($sec.Length -eq 0) { return "" }
    $bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec)
    try {
        return [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
    }
    finally {
        [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
}

function Detect-PostgresPort {
    foreach ($p in @(5433, 5432)) {
        try {
            $client = New-Object System.Net.Sockets.TcpClient
            $iar = $client.BeginConnect("127.0.0.1", $p, $null, $null)
            $ok = $iar.AsyncWaitHandle.WaitOne(350, $false)
            if ($ok -and $client.Connected) {
                $client.Close()
                return [string]$p
            }
            $client.Close()
        }
        catch {}
    }
    return "5432"
}

function Read-EnvMap {
    param([string]$Path)
    $map = @{}
    if (-not (Test-Path $Path)) { return $map }
    foreach ($line in Get-Content $Path -Encoding UTF8) {
        $trimmed = $line.Trim()
        if (-not $trimmed -or $trimmed.StartsWith("#")) { continue }
        $idx = $trimmed.IndexOf("=")
        if ($idx -le 0) { continue }
        $map[$trimmed.Substring(0, $idx).Trim()] = $trimmed.Substring($idx + 1).Trim()
    }
    return $map
}

function Get-RealLanIps {
    $ips = Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
        Where-Object {
            $_.InterfaceAlias -notmatch "Loopback|vEthernet|WSL|Hyper-V|VirtualBox|VMware|Docker|Proton|ProTUN|TAP" -and
            $_.IPAddress -notmatch "^169\.254" -and
            $_.PrefixOrigin -ne "WellKnown"
        } |
        Select-Object -ExpandProperty IPAddress
    return @($ips)
}

function Run-InstallServer {
    if (-not (Test-IsAdmin)) {
        Invoke-ElevatedAction -TargetAction "InstallServer"
        return
    }

    Clear-Host
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host "  INSTALACIÓN PC PRINCIPAL (SERVIDOR FERRETERÍA V&M)" -ForegroundColor Cyan
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host ""

    $detectedPgPort = Detect-PostgresPort
    Write-Host "Puerto PostgreSQL detectado en este equipo: $detectedPgPort" -ForegroundColor Gray
    $pgPortStr = Read-Default -Prompt "1. Puerto de PostgreSQL" -DefaultValue $detectedPgPort
    $appPortStr = Read-Default -Prompt "2. Puerto web de la aplicación" -DefaultValue "8080"
    $dbUser = Read-Default -Prompt "3. Usuario de base de datos para la app" -DefaultValue "ferreteria_app"
    $dbName = Read-Default -Prompt "4. Nombre de la base de datos" -DefaultValue "ferreteria_vm_prod"

    $dbPass = Read-Default -Prompt "5. Contraseña para '$dbUser' (Enter para autogenerar)" -DefaultValue ""
    $pgAdminPass = Read-SecretPlain -Prompt "6. Contraseña del usuario administrador 'postgres' (Enter para omitir si ya existe)"

    # Verificar si hay alguna red física en perfil Público
    $publicProfiles = @(Get-NetConnectionProfile -ErrorAction SilentlyContinue | Where-Object {
        $_.NetworkCategory -eq "Public" -and
        $_.InterfaceAlias -notmatch "Loopback|vEthernet|WSL|Hyper-V|VirtualBox|VMware|Docker|Proton|ProTUN|TAP"
    })
    if ($publicProfiles.Count -gt 0) {
        Write-Host ""
        Write-Host "AVISO: Tienes conexiones de red marcadas como 'Pública':" -ForegroundColor Yellow
        $publicProfiles | ForEach-Object { Write-Host "  - $($_.InterfaceAlias) ($($_.Name))" -ForegroundColor Yellow }
        $setPriv = Read-Default -Prompt "¿Cambiarlas a perfil 'Privada' para permitir acceso desde la red local? (S/N)" -DefaultValue "S"
        if ($setPriv -match "^[sSyY]") {
            foreach ($prof in $publicProfiles) {
                try {
                    Set-NetConnectionProfile -InterfaceIndex $prof.InterfaceIndex -NetworkCategory Private
                    Write-Host "Perfil cambiado a Privada en '$($prof.InterfaceAlias)'." -ForegroundColor Green
                }
                catch {
                    Write-Warning "No se pudo cambiar el perfil de '$($prof.InterfaceAlias)': $_"
                }
            }
        }
    }

    Write-Host ""
    Write-Host "Ejecutando instalador..." -ForegroundColor Cyan
    $installerPath = Join-Path $PSScriptRoot "instalar.ps1"
    $params = @{
        Port   = [int]$appPortStr
        PgPort = [int]$pgPortStr
        DbUser = $dbUser
        DbName = $dbName
    }
    if ($dbPass) { $params["DbPassword"] = $dbPass }
    if ($pgAdminPass) { $params["PgAdminPassword"] = $pgAdminPass }

    & $installerPath @params
}

function Run-InstallClient {
    Clear-Host
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host "  CONFIGURAR PC SECUNDARIA (ACCESO DIRECTO LAN)" -ForegroundColor Cyan
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host ""
    Write-Host "En esta PC no se instala servidor ni base de datos." -ForegroundColor Gray
    Write-Host ""

    $serverHost = ""
    while ([string]::IsNullOrWhiteSpace($serverHost)) {
        $serverHost = Read-Default -Prompt "1. IP o nombre de la PC Principal (ej. 192.168.0.185 o CAJA-PRINCIPAL)"
    }
    $appPortStr = Read-Default -Prompt "2. Puerto de la aplicación" -DefaultValue "8080"

    $iconCandidates = @(
        (Join-Path $PSScriptRoot "app\ferreteria-vm.ico"),
        (Join-Path $PSScriptRoot "ferreteria-vm.ico"),
        "C:\FerreteriaVM\app\ferreteria-vm.ico"
    )
    $iconPath = $iconCandidates | Where-Object { Test-Path $_ } | Select-Object -First 1

    $clientScript = Join-Path $PSScriptRoot "crear-acceso-lan.ps1"
    if (-not (Test-Path $clientScript)) {
        throw "No se encontró crear-acceso-lan.ps1 en $PSScriptRoot"
    }

    & $clientScript -ServerHost $serverHost -Port ([int]$appPortStr) -IconPath $iconPath
    Write-Host ""
    Write-Host "Listo. Ya puedes abrir 'Ferretería V&M' desde el Escritorio." -ForegroundColor Green
}

function Run-UpdateApp {
    if (-not (Test-IsAdmin)) {
        Invoke-ElevatedAction -TargetAction "UpdateApp"
        return
    }

    Clear-Host
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host "  ACTUALIZAR FERRETERÍA V&M (CON ROLLBACK)" -ForegroundColor Cyan
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host ""

    $jarPath = Read-Default -Prompt "Arrastra aquí el nuevo archivo ferreteria-vm.jar (o escribe su ruta)"
    $jarPath = $jarPath.Trim('"').Trim("'")
    if (-not $jarPath -or -not (Test-Path $jarPath)) {
        throw "No se encontró el archivo JAR en: $jarPath"
    }

    $updater = "C:\FerreteriaVM\actualizar.ps1"
    if (-not (Test-Path $updater)) {
        $updater = Join-Path $PSScriptRoot "actualizar.ps1"
    }
    & $updater -NewJarPath $jarPath
}

function Run-BackupDb {
    Clear-Host
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host "  RESPALDO MANUAL DE BASE DE DATOS (pg_dump)" -ForegroundColor Cyan
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host ""

    $envFile = "C:\FerreteriaVM\config\ferreteria.env"
    if (-not (Test-Path $envFile)) {
        throw "No se encontró $envFile. Ejecuta primero la instalación del servidor."
    }

    $envMap = Read-EnvMap -Path $envFile
    $pgHost = "localhost"
    $pgPort = "5433"
    $dbName = "ferreteria_vm"
    if ($envMap["DB_URL"] -match "^jdbc:postgresql://([^:/]+):(\d+)/([^?]+)") {
        $pgHost = $matches[1]
        $pgPort = $matches[2]
        $dbName = $matches[3]
    }
    elseif ($envMap["DB_URL"] -match "^jdbc:postgresql://([^:/]+)/([^?]+)") {
        $pgHost = $matches[1]
        $pgPort = "5432"
        $dbName = $matches[2]
    }

    $pgDump = @(
        "C:\Program Files\PostgreSQL\18\bin\pg_dump.exe",
        "C:\Program Files\PostgreSQL\17\bin\pg_dump.exe",
        "C:\Program Files\PostgreSQL\16\bin\pg_dump.exe",
        "C:\Program Files\PostgreSQL\15\bin\pg_dump.exe"
    ) | Where-Object { Test-Path $_ } | Select-Object -First 1
    if (-not $pgDump) {
        $cmd = Get-Command pg_dump.exe -ErrorAction SilentlyContinue
        if ($cmd) { $pgDump = $cmd.Source }
    }
    if (-not $pgDump) {
        throw "No se encontró pg_dump.exe en el sistema."
    }

    $backupsDir = "C:\FerreteriaVM\backups"
    New-Item -ItemType Directory -Path $backupsDir -Force | Out-Null
    $timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
    $dumpFile = Join-Path $backupsDir "manual-$timestamp.dump"

    Write-Host "Respaldando BD '$dbName' ($pgHost`:$pgPort)..." -ForegroundColor Cyan
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $env:PGPASSWORD = $envMap["DB_PASSWORD"]
    try {
        $out = & $pgDump -h $pgHost -p $pgPort -U $envMap["DB_USER"] -Fc -f $dumpFile $dbName 2>&1
        if ($LASTEXITCODE -ne 0) {
            throw "pg_dump falló (exit $LASTEXITCODE): $($out -join ' ')"
        }
    }
    finally {
        Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
        $ErrorActionPreference = $prevEap
    }

    $sizeKb = [Math]::Round((Get-Item $dumpFile).Length / 1KB, 1)
    Write-Host "Respaldo creado exitosamente: $dumpFile ($sizeKb KB)" -ForegroundColor Green
    Write-Host "Recomendación: copia este archivo a un pendrive o nube." -ForegroundColor Gray
}

function Run-CheckStatus {
    Clear-Host
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host "  ESTADO DE FERRETERÍA V&M Y ACCESO EN RED" -ForegroundColor Cyan
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host ""

    $svc = Get-Service -Name "FerreteriaVM" -ErrorAction SilentlyContinue
    if ($svc) {
        $color = if ($svc.Status -eq "Running") { "Green" } else { "Red" }
        Write-Host "Servicio FerreteriaVM : $($svc.Status)" -ForegroundColor $color
    }
    else {
        Write-Host "Servicio FerreteriaVM : No instalado en este equipo" -ForegroundColor Yellow
    }

    $pgSvcs = @(Get-Service -Name "*postgres*" -ErrorAction SilentlyContinue)
    foreach ($pg in $pgSvcs) {
        $pgColor = if ($pg.Status -eq "Running") { "Green" } else { "Red" }
        Write-Host "PostgreSQL ($($pg.Name)) : $($pg.Status)" -ForegroundColor $pgColor
    }

    $envMap = Read-EnvMap -Path "C:\FerreteriaVM\config\ferreteria.env"
    $port = if ($envMap["SERVER_PORT"]) { $envMap["SERVER_PORT"] } else { "8080" }

    try {
        $resp = Invoke-WebRequest -Uri "http://127.0.0.1:$port/api/health" -UseBasicParsing -TimeoutSec 3
        Write-Host "Salud (/api/health)   : HTTP $($resp.StatusCode) OK" -ForegroundColor Green
    }
    catch {
        Write-Host "Salud (/api/health)   : Sin respuesta ($($_.Exception.Message))" -ForegroundColor Red
    }

    Write-Host ""
    Write-Host "Nombre de este equipo : $env:COMPUTERNAME" -ForegroundColor White
    Write-Host "URL local             : http://localhost:$port" -ForegroundColor White
    $lanIps = Get-RealLanIps
    foreach ($ip in $lanIps) {
        Write-Host "URL para LAN/Teléfono : http://${ip}:$port" -ForegroundColor Cyan
    }
}

function Pause-Screen {
    Write-Host ""
    Read-Host "Presiona Enter para continuar"
}

if ($Action -ne "Menu") {
    try {
        switch ($Action) {
            "InstallServer" { Run-InstallServer }
            "InstallClient" { Run-InstallClient }
            "UpdateApp"     { Run-UpdateApp }
            "BackupDb"      { Run-BackupDb }
            "CheckStatus"   { Run-CheckStatus }
        }
    }
    catch {
        Write-Host ""
        Write-Host "ERROR: $_" -ForegroundColor Red
    }
    Pause-Screen
    exit 0
}

while ($true) {
    Clear-Host
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host "         ASISTENTE FERRETERÍA V&M (WINDOWS)" -ForegroundColor Cyan
    Write-Host "=====================================================" -ForegroundColor Cyan
    Write-Host ""
    Write-Host "  1) Instalar / Configurar PC PRINCIPAL (Servidor)"
    Write-Host "  2) Configurar PC SECUNDARIA (Solo acceso directo LAN)"
    Write-Host "  3) Actualizar aplicación (nuevo .jar con rollback)"
    Write-Host "  4) Generar respaldo manual de base de datos"
    Write-Host "  5) Ver estado del servicio y dirección LAN"
    Write-Host "  0) Salir"
    Write-Host ""

    $choice = (Read-Host "Elige una opción [0-5]").Trim()
    try {
        switch ($choice) {
            "1" { Run-InstallServer; Pause-Screen }
            "2" { Run-InstallClient; Pause-Screen }
            "3" { Run-UpdateApp; Pause-Screen }
            "4" { Run-BackupDb; Pause-Screen }
            "5" { Run-CheckStatus; Pause-Screen }
            "0" { exit 0 }
            default { Write-Host "Opción no válida." -ForegroundColor Yellow; Start-Sleep -Seconds 1 }
        }
    }
    catch {
        Write-Host ""
        Write-Host "ERROR: $_" -ForegroundColor Red
        Pause-Screen
    }
}
