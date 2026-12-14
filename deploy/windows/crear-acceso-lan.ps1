<#
.SYNOPSIS
    Crea el acceso directo "Ferretería V&M" en el Escritorio en modo ventana dedicada (--app=).
#>
param(
    [Parameter(Mandatory = $false)]
    [string]$ServerHost = "localhost",
    [int]$Port = 8080,
    [string]$IconPath = "C:\FerreteriaVM\app\ferreteria-vm.ico"
)

$ErrorActionPreference = "Stop"

$TargetUrl = "http://${ServerHost}:${Port}"
$Desktop = [Environment]::GetFolderPath("Desktop")
$ShortcutPath = Join-Path $Desktop "Ferretería V&M.lnk"

$EdgeCandidates = @(
    "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe",
    "${env:ProgramFiles}\Microsoft\Edge\Application\msedge.exe"
)
$ChromeCandidates = @(
    "${env:ProgramFiles}\Google\Chrome\Application\chrome.exe",
    "${env:ProgramFiles(x86)}\Google\Chrome\Application\chrome.exe"
)

$BrowserExe = ($EdgeCandidates + $ChromeCandidates | Where-Object { Test-Path $_ } | Select-Object -First 1)

$Shell = New-Object -ComObject WScript.Shell
$Shortcut = $Shell.CreateShortcut($ShortcutPath)

if ($BrowserExe) {
    $Shortcut.TargetPath = $BrowserExe
    $Shortcut.Arguments = "--app=$TargetUrl"
}
else {
    $Shortcut.TargetPath = $TargetUrl
}

if ($IconPath -and (Test-Path $IconPath)) {
    $Shortcut.IconLocation = $IconPath
}
$Shortcut.Description = "Ferretería V&M — Gestión y POS"
$Shortcut.Save()

Write-Host "Acceso directo creado en: $ShortcutPath -> $TargetUrl" -ForegroundColor Green
