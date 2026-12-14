#Requires -RunAsAdministrator
<#
.SYNOPSIS
    Desinstala el servicio Windows Ferretería V&M (conservando la base de datos y backups por seguridad).
#>
param(
    [string]$InstallDir = "C:\FerreteriaVM"
)

$ErrorActionPreference = "Stop"
$WinSwExe = Join-Path $InstallDir "app\FerreteriaVM.exe"

$svc = Get-Service -Name "FerreteriaVM" -ErrorAction SilentlyContinue
if ($svc) {
    if ($svc.Status -eq "Running" -and (Test-Path $WinSwExe)) {
        & $WinSwExe stop
    }
    if (Test-Path $WinSwExe) {
        & $WinSwExe uninstall
    }
    else {
        sc.exe delete FerreteriaVM | Out-Null
    }
    Write-Host "Servicio FerreteriaVM desinstalado." -ForegroundColor Green
}

Write-Host "Los datos en PostgreSQL y respaldos en $InstallDir\backups se han conservado intactos." -ForegroundColor Yellow
