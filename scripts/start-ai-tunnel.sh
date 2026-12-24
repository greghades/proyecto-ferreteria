#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${ROOT_DIR}/.env.ai"
COMPOSE_FILE="${ROOT_DIR}/docker-compose.ai.yml"
MODE="${1:-ngrok}"

if [[ -f "${ENV_FILE}" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "${ENV_FILE}"
  set +a
else
  echo "[WARN] No se encontró ${ENV_FILE}. Copia .env.ai.example a .env.ai primero." >&2
fi

N8N_PORT="${N8N_PORT:-5678}"
HEALTH_URL="http://localhost:${N8N_PORT}/healthz"

echo "[1/2] Verificando que n8n esté activo en ${HEALTH_URL}..."
if ! curl -fsS "${HEALTH_URL}" >/dev/null 2>&1; then
  echo "[ERROR] n8n no responde en ${HEALTH_URL}." >&2
  echo "        Levanta el stack primero con:" >&2
  echo "        docker compose -f docker-compose.ai.yml --env-file .env.ai up -d" >&2
  exit 1
fi
echo "      n8n OK."

case "${MODE}" in
  ngrok)
    echo "[2/2] Iniciando túnel HTTPS con ngrok..."
    if [[ -z "${NGROK_AUTHTOKEN:-}" || "${NGROK_AUTHTOKEN}" == REEMPLAZAR* ]]; then
      echo "[ERROR] Configura NGROK_AUTHTOKEN en .env.ai antes de usar el modo ngrok." >&2
      exit 1
    fi

    if command -v docker >/dev/null 2>&1; then
      docker compose -f "${COMPOSE_FILE}" --env-file "${ENV_FILE}" --profile ngrok up -d ngrok
      echo "      Contenedor ferreteria-ai-ngrok iniciado."
      echo "      Inspector local: http://127.0.0.1:4040"
      if [[ -n "${NGROK_DOMAIN:-}" && "${NGROK_DOMAIN}" != REEMPLAZAR* ]]; then
        echo "      URL pública esperada: https://${NGROK_DOMAIN}"
      fi
      echo "      Recuerda verificar que N8N_WEBHOOK_URL en .env.ai coincida con tu URL HTTPS pública."
    elif command -v ngrok >/dev/null 2>&1; then
      ngrok config add-authtoken "${NGROK_AUTHTOKEN}" >/dev/null
      if [[ -n "${NGROK_DOMAIN:-}" && "${NGROK_DOMAIN}" != REEMPLAZAR* ]]; then
        exec ngrok http "${N8N_PORT}" --url="${NGROK_DOMAIN}"
      else
        exec ngrok http "${N8N_PORT}"
      fi
    else
      echo "[ERROR] No se encontró ni 'docker' ni 'ngrok' en el PATH." >&2
      exit 1
    fi
    ;;

  ssh)
    echo "[2/2] Iniciando túnel SSH reverso hacia localhost:${N8N_PORT}..."
    echo "      IMPORTANTE: Si la URL HTTPS generada cambia respecto a N8N_WEBHOOK_URL en .env.ai,"
    echo "      actualiza N8N_WEBHOOK_URL y recrea n8n:"
    echo "      docker compose -f docker-compose.ai.yml --env-file .env.ai up -d n8n"
    echo ""
    if [[ -n "${SSH_TUNNEL_HOST:-}" && -n "${SSH_TUNNEL_USER:-}" ]]; then
      REMOTE_PORT="${SSH_TUNNEL_REMOTE_PORT:-80}"
      LOCAL_PORT="${SSH_TUNNEL_LOCAL_PORT:-${N8N_PORT}}"
      exec ssh -o ServerAliveInterval=30 -o ExitOnForwardFailure=yes -N \
        -R "${REMOTE_PORT}:localhost:${LOCAL_PORT}" \
        "${SSH_TUNNEL_USER}@${SSH_TUNNEL_HOST}"
    else
      exec ssh -o ServerAliveInterval=30 -o StrictHostKeyChecking=accept-new \
        -R "80:localhost:${N8N_PORT}" nokey@localhost.run
    fi
    ;;

  *)
    echo "Uso: $0 [ngrok|ssh]" >&2
    exit 1
    ;;
esac
