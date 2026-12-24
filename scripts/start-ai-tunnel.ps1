param(
    [ValidateSet("ngrok", "ssh")]
    [string]$Mode = "ngrok"
)

$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$EnvFile = Join-Path $RootDir ".env.ai"
$ComposeFile = Join-Path $RootDir "docker-compose.ai.yml"

if (Test-Path $EnvFile) {
    Get-Content $EnvFile | ForEach-Object {
        $line = $_.Trim()
        if (-not $line -or $line.StartsWith("#")) { return }
        $idx = $line.IndexOf("=")
        if ($idx -gt 0) {
            $name = $line.Substring(0, $idx).Trim()
            $val = $line.Substring($idx + 1).Trim()
            [Environment]::SetEnvironmentVariable($name, $val, "Process")
        }
    }
} else {
    Write-Warning "No se encontró $EnvFile. Copia .env.ai.example a .env.ai primero."
}

$n8nPort = if ($env:N8N_PORT) { $env:N8N_PORT } else { "5678" }
$healthUrl = "http://localhost:$n8nPort/healthz"

Write-Host "[1/2] Verificando que n8n esté activo en $healthUrl..."
try {
    $resp = Invoke-WebRequest -Uri $healthUrl -UseBasicParsing -TimeoutSec 5
    if ($resp.StatusCode -ne 200) {
        throw "HTTP $($resp.StatusCode)"
    }
    Write-Host "      n8n OK."
} catch {
    Write-Error "n8n no responde en $healthUrl. Levanta el stack primero con: docker compose -f docker-compose.ai.yml --env-file .env.ai up -d"
    exit 1
}

if ($Mode -eq "ngrok") {
    Write-Host "[2/2] Iniciando túnel HTTPS con ngrok..."
    if (-not $env:NGROK_AUTHTOKEN -or $env:NGROK_AUTHTOKEN.StartsWith("REEMPLAZAR")) {
        Write-Error "Configura NGROK_AUTHTOKEN en .env.ai antes de usar el modo ngrok."
        exit 1
    }

    if (Get-Command docker -ErrorAction SilentlyContinue) {
        docker compose -f $ComposeFile --env-file $EnvFile --profile ngrok up -d ngrok
        Write-Host "      Contenedor ferreteria-ai-ngrok iniciado."
        Write-Host "      Inspector local: http://127.0.0.1:4040"
        if ($env:NGROK_DOMAIN -and -not $env:NGROK_DOMAIN.StartsWith("REEMPLAZAR")) {
            Write-Host "      URL pública esperada: https://$($env:NGROK_DOMAIN)"
        }
        Write-Host "      Verifica que N8N_WEBHOOK_URL en .env.ai coincida con tu URL HTTPS pública."
    } elseif (Get-Command ngrok -ErrorAction SilentlyContinue) {
        ngrok config add-authtoken $env:NGROK_AUTHTOKEN | Out-Null
        if ($env:NGROK_DOMAIN -and -not $env:NGROK_DOMAIN.StartsWith("REEMPLAZAR")) {
            ngrok http $n8nPort --url="$($env:NGROK_DOMAIN)"
        } else {
            ngrok http $n8nPort
        }
    } else {
        Write-Error "No se encontró ni 'docker' ni 'ngrok' en el PATH."
        exit 1
    }
} elseif ($Mode -eq "ssh") {
    Write-Host "[2/2] Iniciando túnel SSH reverso hacia localhost:$n8nPort..."
    Write-Host "      IMPORTANTE: Si la URL HTTPS generada cambia respecto a N8N_WEBHOOK_URL en .env.ai,"
    Write-Host "      actualiza N8N_WEBHOOK_URL y recrea n8n:"
    Write-Host "      docker compose -f docker-compose.ai.yml --env-file .env.ai up -d n8n"
    Write-Host ""
    if ($env:SSH_TUNNEL_HOST -and $env:SSH_TUNNEL_USER) {
        $remotePort = if ($env:SSH_TUNNEL_REMOTE_PORT) { $env:SSH_TUNNEL_REMOTE_PORT } else { "80" }
        $localPort = if ($env:SSH_TUNNEL_LOCAL_PORT) { $env:SSH_TUNNEL_LOCAL_PORT } else { $n8nPort }
        ssh -o ServerAliveInterval=30 -o ExitOnForwardFailure=yes -N -R "${remotePort}:localhost:${localPort}" "$($env:SSH_TUNNEL_USER)@$($env:SSH_TUNNEL_HOST)"
    } else {
        ssh -o ServerAliveInterval=30 -o StrictHostKeyChecking=accept-new -R "80:localhost:$n8nPort" "nokey@localhost.run"
    }
}
