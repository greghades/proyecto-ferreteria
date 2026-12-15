#Requires -RunAsAdministrator
<#
.SYNOPSIS
    Instalador nativo de Ferretería V&M para Windows 10/11 (LAN, sin Docker).
#>
param(
    [string]$InstallDir = "C:\FerreteriaVM",
    [int]$Port = 8080,
    [int]$PgPort = 5433,
    [string]$DbName = "ferreteria_vm",
    [string]$DbUser = "ferreteria",
    [string]$DbPassword = "",
    [string]$PgAdminUser = "postgres",
    [string]$PgAdminPassword = "",
    [switch]$ForceEnv,
    [switch]$SkipDbSetup
)

$ErrorActionPreference = "Stop"

function New-RandomSecret {
    $bytes = New-Object byte[] 48
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    return [Convert]::ToBase64String($bytes)
}

function Read-EnvFile {
    param([string]$Path)
    $map = [ordered]@{}
    if (-not (Test-Path $Path)) { return $map }
    foreach ($line in Get-Content $Path -Encoding UTF8) {
        $trimmed = $line.Trim()
        if (-not $trimmed -or $trimmed.StartsWith("#")) { continue }
        $idx = $trimmed.IndexOf("=")
        if ($idx -le 0) { continue }
        $k = $trimmed.Substring(0, $idx).Trim()
        $v = $trimmed.Substring($idx + 1).Trim()
        $map[$k] = $v
    }
    return $map
}

function Write-EnvFileUtf8NoBom {
    param(
        [string]$Path,
        [System.Collections.IDictionary]$Values
    )
    $lines = foreach ($key in $Values.Keys) {
        "$key=$($Values[$key])"
    }
    $content = ($lines -join "`r`n") + "`r`n"
    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($Path, $content, $utf8NoBom)
}

function Parse-JdbcUrl {
    param(
        [string]$Url,
        [string]$DefaultHost = "localhost",
        [string]$DefaultPort = "5433",
        [string]$DefaultDb = "ferreteria_vm"
    )
    $result = @{
        Host = $DefaultHost
        Port = $DefaultPort
        Database = $DefaultDb
    }
    if ($Url -match "^jdbc:postgresql://([^:/]+):(\d+)/([^?]+)") {
        $result.Host = $matches[1]
        $result.Port = $matches[2]
        $result.Database = $matches[3]
    }
    elseif ($Url -match "^jdbc:postgresql://([^:/]+)/([^?]+)") {
        $result.Host = $matches[1]
        $result.Port = "5432"
        $result.Database = $matches[2]
    }
    return $result
}

function Find-PostgresBin {
    $candidates = @(
        "C:\Program Files\PostgreSQL\18\bin",
        "C:\Program Files\PostgreSQL\17\bin",
        "C:\Program Files\PostgreSQL\16\bin",
        "C:\Program Files\PostgreSQL\15\bin"
    )
    foreach ($dir in $candidates) {
        if (Test-Path (Join-Path $dir "psql.exe")) { return $dir }
    }
    $cmd = Get-Command psql.exe -ErrorAction SilentlyContinue
    if ($cmd) { return Split-Path $cmd.Source -Parent }
    return $null
}

function Find-PostgresServiceName {
    $services = @(Get-Service -Name "postgresql-x64-*" -ErrorAction SilentlyContinue)
    if ($services.Count -eq 0) {
        $services = @(Get-Service -Name "*postgres*" -ErrorAction SilentlyContinue)
    }
    $running = $services | Where-Object { $_.Status -eq "Running" } | Select-Object -First 1
    if ($running) { return $running.Name }
    if ($services.Count -gt 0) { return $services[0].Name }
    return $null
}

function Invoke-Psql {
    param(
        [string]$PsqlPath,
        [string[]]$Arguments,
        [string]$Password = ""
    )
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    if ($Password) {
        $env:PGPASSWORD = $Password
    }
    else {
        Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    }
    try {
        $rawOutput = & $PsqlPath @Arguments 2>&1
        $code = $LASTEXITCODE
        $text = ($rawOutput | ForEach-Object { $_.ToString() }) -join "`n"
        return @{
            ExitCode = $code
            Output   = $text.Trim()
        }
    }
    finally {
        Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
        $ErrorActionPreference = $prevEap
    }
}

function Stop-ExistingService {
    param([string]$WinSwExe)
    $existingSvc = Get-Service -Name "FerreteriaVM" -ErrorAction SilentlyContinue
    if (-not $existingSvc) { return }

    # Evitar reinicio automático por SCM mientras se reinstala
    & sc.exe failure FerreteriaVM reset= 0 actions= "" 2>&1 | Out-Null

    if ($existingSvc.Status -ne "Stopped") {
        Write-Host "Deteniendo servicio existente FerreteriaVM..."
        try {
            if (Test-Path $WinSwExe) {
                & $WinSwExe stop | Out-Null
            }
            else {
                Stop-Service -Name "FerreteriaVM" -Force -ErrorAction SilentlyContinue
            }
        }
        catch {
            Stop-Service -Name "FerreteriaVM" -Force -ErrorAction SilentlyContinue
        }

        for ($i = 0; $i -lt 20; $i++) {
            $svcNow = Get-Service -Name "FerreteriaVM" -ErrorAction SilentlyContinue
            if (-not $svcNow -or $svcNow.Status -eq "Stopped") { break }
            Start-Sleep -Milliseconds 500
        }
    }
}

function Set-ServiceXmlConfig {
    param(
        [string]$XmlPath,
        [string]$JavaExe,
        [string]$EnvFile,
        [string]$PgServiceName
    )
    [xml]$xml = Get-Content $XmlPath -Encoding UTF8
    $WorkDir = [string](Join-Path $InstallDir "app")
    $LogDir = [string](Join-Path $InstallDir "logs")
    $xml.service.SelectSingleNode("executable").InnerText = [string]$JavaExe
    $xml.service.SelectSingleNode("workingdirectory").InnerText = $WorkDir
    $xml.service.SelectSingleNode("arguments").InnerText = "-Xms256m -Xmx768m -Dfile.encoding=UTF-8 -jar `"$InstallDir\app\ferreteria-vm.jar`""
    $xml.service.SelectSingleNode("logpath").InnerText = $LogDir

    # Actualizar dependencia de PostgreSQL según el servicio real instalado
    $dependNodes = $xml.service.SelectNodes("depend")
    foreach ($dep in $dependNodes) {
        if ($dep.InnerText -match "postgres") {
            if ($PgServiceName) {
                $dep.InnerText = $PgServiceName
            }
            else {
                [void]$xml.service.RemoveChild($dep)
            }
        }
    }

    # Limpiar <env> previos y cargar desde ferreteria.env
    $existingEnvs = $xml.service.SelectNodes("env")
    foreach ($node in $existingEnvs) {
        [void]$xml.service.RemoveChild($node)
    }
    $envEntries = Read-EnvFile -Path $EnvFile
    foreach ($k in $envEntries.Keys) {
        $envNode = $xml.CreateElement("env")
        $envNode.SetAttribute("name", $k)
        $envNode.SetAttribute("value", $envEntries[$k])
        [void]$xml.service.AppendChild($envNode)
    }
    $xml.Save($XmlPath)
}

Write-Host "=== Instalando Ferretería V&M en $InstallDir ===" -ForegroundColor Cyan

# 1. Crear estructura estándar
foreach ($sub in @("app", "config", "logs", "backups")) {
    New-Item -ItemType Directory -Path (Join-Path $InstallDir $sub) -Force | Out-Null
}

$SourceAppDir = Join-Path $PSScriptRoot "app"
$TargetAppDir = Join-Path $InstallDir "app"
$WinSwExe = Join-Path $TargetAppDir "FerreteriaVM.exe"

# 1.5 Detener servicio existente ANTES de sobrescribir archivos/XML
Stop-ExistingService -WinSwExe $WinSwExe

# 2. Copiar artefactos de la app y scripts operativos
Copy-Item (Join-Path $SourceAppDir "ferreteria-vm.jar") (Join-Path $TargetAppDir "ferreteria-vm.jar") -Force
Copy-Item (Join-Path $SourceAppDir "FerreteriaVM.xml") (Join-Path $TargetAppDir "FerreteriaVM.xml") -Force

if (Test-Path (Join-Path $SourceAppDir "ferreteria-vm.ico")) {
    Copy-Item (Join-Path $SourceAppDir "ferreteria-vm.ico") (Join-Path $TargetAppDir "ferreteria-vm.ico") -Force
}
if (Test-Path (Join-Path $SourceAppDir "FerreteriaVM.exe")) {
    Copy-Item (Join-Path $SourceAppDir "FerreteriaVM.exe") (Join-Path $TargetAppDir "FerreteriaVM.exe") -Force
}
foreach ($scriptName in @("actualizar.ps1", "desinstalar.ps1", "crear-acceso-lan.ps1")) {
    $srcScript = Join-Path $PSScriptRoot $scriptName
    if (Test-Path $srcScript) {
        Copy-Item $srcScript (Join-Path $InstallDir $scriptName) -Force
    }
}
if (Test-Path (Join-Path $PSScriptRoot "runtime\jre")) {
    $TargetJre = Join-Path $InstallDir "runtime\jre"
    New-Item -ItemType Directory -Path $TargetJre -Force | Out-Null
    Copy-Item (Join-Path $PSScriptRoot "runtime\jre\*") $TargetJre -Recurse -Force
}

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

# 4. Generar o actualizar config\ferreteria.env
$EnvFile = Join-Path $InstallDir "config\ferreteria.env"
$ReleaseEnvFile = Join-Path $PSScriptRoot "config\ferreteria.env"
$ReleaseEnvMap = Read-EnvFile -Path $ReleaseEnvFile

if (-not (Test-Path $EnvFile) -or $ForceEnv) {
    $relJdbc = Parse-JdbcUrl -Url $ReleaseEnvMap["DB_URL"] -DefaultPort ([string]$PgPort) -DefaultDb $DbName

    $finalPort = if ($PSBoundParameters.ContainsKey("Port")) { [string]$Port } elseif ($ReleaseEnvMap["SERVER_PORT"]) { $ReleaseEnvMap["SERVER_PORT"] } else { [string]$Port }
    $finalAddress = if ($ReleaseEnvMap["SERVER_ADDRESS"]) { $ReleaseEnvMap["SERVER_ADDRESS"] } else { "0.0.0.0" }
    $finalPgHost = $relJdbc.Host
    $finalPgPort = if ($PSBoundParameters.ContainsKey("PgPort")) { [string]$PgPort } else { $relJdbc.Port }
    $finalDbName = if ($PSBoundParameters.ContainsKey("DbName")) { $DbName } else { $relJdbc.Database }
    $finalDbUser = if ($PSBoundParameters.ContainsKey("DbUser")) { $DbUser } elseif ($ReleaseEnvMap["DB_USER"]) { $ReleaseEnvMap["DB_USER"] } else { $DbUser }

    $finalDbPass = $DbPassword
    if (-not $finalDbPass -and $ReleaseEnvMap["DB_PASSWORD"] -and $ReleaseEnvMap["DB_PASSWORD"] -ne "CAMBIAR_CLAVE_SEGURA") {
        $finalDbPass = $ReleaseEnvMap["DB_PASSWORD"]
    }
    if (-not $finalDbPass) {
        $finalDbPass = -join ((48..57) + (65..90) + (97..122) | Get-Random -Count 20 | ForEach-Object { [char]$_ })
    }

    $finalJwt = $ReleaseEnvMap["APP_JWT_SECRET"]
    if (-not $finalJwt -or $finalJwt -eq "REEMPLAZAR_POR_SECRETO_ALEATORIO_MIN_32_CHARS" -or $finalJwt.Length -lt 32) {
        $finalJwt = New-RandomSecret
    }

    $newEnv = [ordered]@{
        SERVER_PORT = $finalPort
        SERVER_ADDRESS = $finalAddress
        DB_URL = "jdbc:postgresql://${finalPgHost}:${finalPgPort}/${finalDbName}"
        DB_USER = $finalDbUser
        DB_PASSWORD = $finalDbPass
        APP_JWT_SECRET = $finalJwt
        APP_JWT_EXPIRATION_SECONDS = if ($ReleaseEnvMap["APP_JWT_EXPIRATION_SECONDS"]) { $ReleaseEnvMap["APP_JWT_EXPIRATION_SECONDS"] } else { "43200" }
        APP_BCV_URL = if ($ReleaseEnvMap["APP_BCV_URL"]) { $ReleaseEnvMap["APP_BCV_URL"] } else { "https://ve.dolarapi.com/v1/dolares/oficial" }
        APP_BCV_TIMEOUT_MS = if ($ReleaseEnvMap["APP_BCV_TIMEOUT_MS"]) { $ReleaseEnvMap["APP_BCV_TIMEOUT_MS"] } else { "4000" }
        APP_BCV_SYNC_ON_STARTUP = if ($ReleaseEnvMap["APP_BCV_SYNC_ON_STARTUP"]) { $ReleaseEnvMap["APP_BCV_SYNC_ON_STARTUP"] } else { "true" }
        APP_BCV_AUTO_SYNC_COOLDOWN_SECONDS = if ($ReleaseEnvMap["APP_BCV_AUTO_SYNC_COOLDOWN_SECONDS"]) { $ReleaseEnvMap["APP_BCV_AUTO_SYNC_COOLDOWN_SECONDS"] } else { "300" }
    }
    Write-EnvFileUtf8NoBom -Path $EnvFile -Values $newEnv
    Write-Host "Archivo de configuración creado en $EnvFile" -ForegroundColor Green
}
else {
    $existingMap = Read-EnvFile -Path $EnvFile
    $existingJdbc = Parse-JdbcUrl -Url $existingMap["DB_URL"] -DefaultPort ([string]$PgPort) -DefaultDb $DbName
    $updated = $false

    if ($PSBoundParameters.ContainsKey("Port")) {
        $existingMap["SERVER_PORT"] = [string]$Port
        $updated = $true
    }
    if ($PSBoundParameters.ContainsKey("PgPort") -or $PSBoundParameters.ContainsKey("DbName")) {
        $newPgPort = if ($PSBoundParameters.ContainsKey("PgPort")) { [string]$PgPort } else { $existingJdbc.Port }
        $newDbName = if ($PSBoundParameters.ContainsKey("DbName")) { $DbName } else { $existingJdbc.Database }
        $existingMap["DB_URL"] = "jdbc:postgresql://$($existingJdbc.Host):${newPgPort}/${newDbName}"
        $updated = $true
    }
    if ($PSBoundParameters.ContainsKey("DbUser")) {
        $existingMap["DB_USER"] = $DbUser
        $updated = $true
    }
    if ($PSBoundParameters.ContainsKey("DbPassword") -and $DbPassword) {
        $existingMap["DB_PASSWORD"] = $DbPassword
        $updated = $true
    }

    if ($updated) {
        Write-EnvFileUtf8NoBom -Path $EnvFile -Values $existingMap
        Write-Host "Configuración existente en $EnvFile actualizada con los parámetros indicados." -ForegroundColor Green
    }
    else {
        Write-Host "Conservando configuración existente en $EnvFile" -ForegroundColor Yellow
        if ($ReleaseEnvMap["DB_URL"] -and $existingMap["DB_URL"] -and ($ReleaseEnvMap["DB_URL"] -ne $existingMap["DB_URL"])) {
            Write-Warning "Nota: $ReleaseEnvFile tiene DB_URL=$($ReleaseEnvMap['DB_URL']), pero el archivo activo $EnvFile usa DB_URL=$($existingMap['DB_URL']). Para cambiarlo edita $EnvFile o ejecuta con -PgPort o -ForceEnv."
        }
    }
}

# Cargar valores efectivos desde el archivo activo C:\FerreteriaVM\config\ferreteria.env
$EnvMap = Read-EnvFile -Path $EnvFile
$EffectivePort = if ($EnvMap["SERVER_PORT"]) { [int]$EnvMap["SERVER_PORT"] } else { $Port }
$EffectiveJdbc = Parse-JdbcUrl -Url $EnvMap["DB_URL"] -DefaultPort ([string]$PgPort) -DefaultDb $DbName
$EffectivePgHost = $EffectiveJdbc.Host
$EffectivePgPort = $EffectiveJdbc.Port
$EffectiveDbName = $EffectiveJdbc.Database
$EffectiveDbUser = if ($EnvMap["DB_USER"]) { $EnvMap["DB_USER"] } else { $DbUser }
$EffectivePass = $EnvMap["DB_PASSWORD"]

# 5. Configurar base de datos en PostgreSQL (si no se omite)
if (-not $SkipDbSetup) {
    $PgBin = Find-PostgresBin
    if ($PgBin) {
        $Psql = Join-Path $PgBin "psql.exe"
        Write-Host "Verificando acceso a PostgreSQL ($EffectivePgHost`:$EffectivePgPort, BD '$EffectiveDbName', usuario '$EffectiveDbUser')..."

        # 5a. Verificar primero si el usuario de la app ya puede conectarse
        $appDbReady = $false
        $appCheck = Invoke-Psql -PsqlPath $Psql -Password $EffectivePass -Arguments @(
            "-w", "-h", $EffectivePgHost, "-p", $EffectivePgPort, "-U", $EffectiveDbUser, "-d", $EffectiveDbName, "-tAc", "SELECT 1"
        )
        if ($appCheck.ExitCode -eq 0) {
            $appDbReady = $true
            Write-Host "Conexión a PostgreSQL verificada correctamente con usuario '$EffectiveDbUser'." -ForegroundColor Green
        }

        if (-not $appDbReady) {
            $adminReady = $false
            $adminPassToUse = $PgAdminPassword

            $adminCheck = Invoke-Psql -PsqlPath $Psql -Password $adminPassToUse -Arguments @(
                "-w", "-h", $EffectivePgHost, "-p", $EffectivePgPort, "-U", $PgAdminUser, "-d", "postgres", "-tAc", "SELECT 1"
            )
            if ($adminCheck.ExitCode -eq 0) {
                $adminReady = $true
            }

            if (-not $adminReady -and -not $adminPassToUse -and [Environment]::UserInteractive) {
                $secPass = Read-Host "Ingresa la contraseña del usuario PostgreSQL '$PgAdminUser' (o presiona Enter para omitir)" -AsSecureString
                if ($secPass.Length -gt 0) {
                    $bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($secPass)
                    try {
                        $adminPassToUse = [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
                    }
                    finally {
                        [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
                    }
                    $adminCheck = Invoke-Psql -PsqlPath $Psql -Password $adminPassToUse -Arguments @(
                        "-w", "-h", $EffectivePgHost, "-p", $EffectivePgPort, "-U", $PgAdminUser, "-d", "postgres", "-tAc", "SELECT 1"
                    )
                    if ($adminCheck.ExitCode -eq 0) {
                        $adminReady = $true
                    }
                }
            }

            if ($adminReady) {
                $escapedPass = $EffectivePass -replace "'", "''"
                try {
                    $roleRes = Invoke-Psql -PsqlPath $Psql -Password $adminPassToUse -Arguments @(
                        "-w", "-h", $EffectivePgHost, "-p", $EffectivePgPort, "-U", $PgAdminUser, "-d", "postgres", "-tAc", "SELECT 1 FROM pg_roles WHERE rolname='$EffectiveDbUser'"
                    )
                    if ($roleRes.ExitCode -ne 0) { throw "Error consultando pg_roles: $($roleRes.Output)" }

                    if ($roleRes.Output -ne "1") {
                        $createRole = Invoke-Psql -PsqlPath $Psql -Password $adminPassToUse -Arguments @(
                            "-w", "-h", $EffectivePgHost, "-p", $EffectivePgPort, "-U", $PgAdminUser, "-d", "postgres", "-c", "CREATE USER `"$EffectiveDbUser`" WITH LOGIN PASSWORD '$escapedPass';"
                        )
                        if ($createRole.ExitCode -ne 0) { throw "Error creando usuario '$EffectiveDbUser': $($createRole.Output)" }
                        Write-Host "Usuario PostgreSQL '$EffectiveDbUser' creado con LOGIN." -ForegroundColor Green
                    }
                    else {
                        $alterRole = Invoke-Psql -PsqlPath $Psql -Password $adminPassToUse -Arguments @(
                            "-w", "-h", $EffectivePgHost, "-p", $EffectivePgPort, "-U", $PgAdminUser, "-d", "postgres", "-c", "ALTER USER `"$EffectiveDbUser`" WITH LOGIN PASSWORD '$escapedPass';"
                        )
                        if ($alterRole.ExitCode -ne 0) { throw "Error actualizando usuario '$EffectiveDbUser': $($alterRole.Output)" }
                        Write-Host "Usuario PostgreSQL '$EffectiveDbUser' habilitado (LOGIN) y contraseña sincronizada con $EnvFile." -ForegroundColor Green
                    }

                    $dbRes = Invoke-Psql -PsqlPath $Psql -Password $adminPassToUse -Arguments @(
                        "-w", "-h", $EffectivePgHost, "-p", $EffectivePgPort, "-U", $PgAdminUser, "-d", "postgres", "-tAc", "SELECT 1 FROM pg_database WHERE datname='$EffectiveDbName'"
                    )
                    if ($dbRes.ExitCode -ne 0) { throw "Error consultando pg_database: $($dbRes.Output)" }

                    if ($dbRes.Output -ne "1") {
                        $createDb = Invoke-Psql -PsqlPath $Psql -Password $adminPassToUse -Arguments @(
                            "-w", "-h", $EffectivePgHost, "-p", $EffectivePgPort, "-U", $PgAdminUser, "-d", "postgres", "-c", "CREATE DATABASE `"$EffectiveDbName`" OWNER `"$EffectiveDbUser`";"
                        )
                        if ($createDb.ExitCode -ne 0) { throw "Error creando base de datos '$EffectiveDbName': $($createDb.Output)" }
                        Write-Host "Base de datos '$EffectiveDbName' creada." -ForegroundColor Green
                    }
                    else {
                        $alterDb = Invoke-Psql -PsqlPath $Psql -Password $adminPassToUse -Arguments @(
                            "-w", "-h", $EffectivePgHost, "-p", $EffectivePgPort, "-U", $PgAdminUser, "-d", "postgres", "-c", "ALTER DATABASE `"$EffectiveDbName`" OWNER TO `"$EffectiveDbUser`";"
                        )
                        if ($alterDb.ExitCode -ne 0) { throw "Error asignando propietario de '$EffectiveDbName': $($alterDb.Output)" }
                    }

                    $grantSchema = Invoke-Psql -PsqlPath $Psql -Password $adminPassToUse -Arguments @(
                        "-w", "-h", $EffectivePgHost, "-p", $EffectivePgPort, "-U", $PgAdminUser, "-d", $EffectiveDbName, "-c", "GRANT ALL ON SCHEMA public TO `"$EffectiveDbUser`"; ALTER SCHEMA public OWNER TO `"$EffectiveDbUser`";"
                    )
                    if ($grantSchema.ExitCode -ne 0) { throw "Error asignando permisos sobre schema public en '$EffectiveDbName': $($grantSchema.Output)" }
                    Write-Host "Permisos sobre base de datos '$EffectiveDbName' y esquema public verificados." -ForegroundColor Green
                }
                catch {
                    Write-Warning "Error configurando PostgreSQL: $_"
                }
            }
            else {
                Write-Warning "No se pudo autenticar con PostgreSQL ($EffectivePgHost`:$EffectivePgPort) como '$PgAdminUser'. Detalle: $($adminCheck.Output)"
            }
        }
    }
    else {
        Write-Warning "No se detectó psql.exe en rutas estándar ni en PATH. Verifica que PostgreSQL esté instalado y la BD '$EffectiveDbName' creada."
    }
}

# 6. Sincronizar FerreteriaVM.xml e instalar/iniciar el servicio Windows
$XmlPath = Join-Path $TargetAppDir "FerreteriaVM.xml"
$PgServiceName = Find-PostgresServiceName
Set-ServiceXmlConfig -XmlPath $XmlPath -JavaExe $JavaExe -EnvFile $EnvFile -PgServiceName $PgServiceName

$existingSvc = Get-Service -Name "FerreteriaVM" -ErrorAction SilentlyContinue
if ($existingSvc) {
    Stop-ExistingService -WinSwExe $WinSwExe
    & $WinSwExe uninstall | Out-Null
}

Write-Host "Registrando servicio Windows FerreteriaVM..."
& $WinSwExe install
if ($LASTEXITCODE -ne 0) {
    throw "Error al registrar el servicio Windows FerreteriaVM (exit $LASTEXITCODE)."
}
& $WinSwExe start
if ($LASTEXITCODE -ne 0) {
    throw "Error al iniciar el servicio Windows FerreteriaVM (exit $LASTEXITCODE)."
}

# 7. Verificar /api/health
$HealthUrl = "http://127.0.0.1:$EffectivePort/api/health"
$Healthy = $false
$StoppedCount = 0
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
        $svcCheck = Get-Service -Name "FerreteriaVM" -ErrorAction SilentlyContinue
        if ($i -ge 3 -and $svcCheck -and $svcCheck.Status -eq "Stopped") {
            $StoppedCount++
            if ($StoppedCount -ge 2) {
                Write-Warning "El servicio FerreteriaVM se detuvo inesperadamente durante el arranque."
                break
            }
        }
        else {
            $StoppedCount = 0
        }
        Start-Sleep -Seconds 2
    }
}

if (-not $Healthy) {
    Write-Warning "El servicio no respondió en $HealthUrl. Revisa los logs en $InstallDir\logs"
    $outLog = Join-Path $InstallDir "logs\FerreteriaVM.out.log"
    if (Test-Path $outLog) {
        Write-Host "--- Últimas líneas de FerreteriaVM.out.log ---" -ForegroundColor Yellow
        Get-Content $outLog -Tail 20
    }
}
else {
    Write-Host "Servicio Ferretería V&M operativo (200 OK)." -ForegroundColor Green
}

# 8. Regla de Firewall solo para red Privada (LAN)
$RuleName = "FerreteriaVM-LAN-$EffectivePort"
if (-not (Get-NetFirewallRule -DisplayName $RuleName -ErrorAction SilentlyContinue)) {
    New-NetFirewallRule -DisplayName $RuleName -Direction Inbound -Protocol TCP -LocalPort $EffectivePort -Profile Private -Action Allow | Out-Null
    Write-Host "Regla de Firewall creada para puerto $EffectivePort (solo perfil Privado/LAN)."
}

# 9. Acceso directo en Escritorio
$CrearAcceso = Join-Path $InstallDir "crear-acceso-lan.ps1"
if (-not (Test-Path $CrearAcceso)) {
    $CrearAcceso = Join-Path $PSScriptRoot "crear-acceso-lan.ps1"
}
if (Test-Path $CrearAcceso) {
    & $CrearAcceso -ServerHost "localhost" -Port $EffectivePort -IconPath (Join-Path $TargetAppDir "ferreteria-vm.ico")
}

$LanIp = (Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.InterfaceAlias -notmatch "Loopback|vEthernet|WSL|Hyper-V|VirtualBox|VMware|Docker" -and $_.IPAddress -notmatch "^169\.254" -and $_.PrefixOrigin -ne "WellKnown" } | Select-Object -First 1).IPAddress
Write-Host ""
Write-Host "=== Instalación completada ===" -ForegroundColor Green
Write-Host "Acceso local: http://localhost:$EffectivePort"
if ($LanIp) {
    Write-Host "Acceso desde otros equipos LAN: http://${LanIp}:$EffectivePort" -ForegroundColor Cyan
}
