#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${ROOT_DIR}/.env.ai"
COMPOSE_FILE="${ROOT_DIR}/docker-compose.ai.yml"

if [[ ! -f "${ENV_FILE}" ]]; then
  echo "[ERROR] No existe ${ENV_FILE}. Crea una copia desde .env.ai.example primero." >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
source "${ENV_FILE}"
set +a

AI_POSTGRES_USER="${AI_POSTGRES_USER:-ferreteria_ai}"
AI_DB_NAME="${AI_DB_NAME:-ferreteria_ai}"
N8N_DB_NAME="${N8N_DB_NAME:-n8n_db}"
N8N_PORT="${N8N_PORT:-5678}"

echo "[1/4] Validando sintaxis de docker-compose.ai.yml..."
docker compose -f "${COMPOSE_FILE}" --env-file "${ENV_FILE}" config -q
echo "      Compose OK."

echo "[2/4] Verificando salud de contenedores ferreteria-ai-postgres y ferreteria-ai-n8n..."
PG_HEALTH="$(docker inspect --format='{{.State.Health.Status}}' ferreteria-ai-postgres 2>/dev/null || echo 'missing')"
N8N_HEALTH="$(docker inspect --format='{{.State.Health.Status}}' ferreteria-ai-n8n 2>/dev/null || echo 'missing')"
if [[ "${PG_HEALTH}" != "healthy" || "${N8N_HEALTH}" != "healthy" ]]; then
  echo "[ERROR] Estado inesperado: ai-postgres=${PG_HEALTH}, n8n=${N8N_HEALTH}" >&2
  exit 1
fi
echo "      Contenedores saludables (ai-postgres=healthy, n8n=healthy)."

echo "[3/4] Verificando endpoint HTTP de n8n (http://localhost:${N8N_PORT}/healthz)..."
curl -fsS "http://localhost:${N8N_PORT}/healthz" >/dev/null
echo "      n8n /healthz 200 OK."

echo "[4/4] Verificando bases de datos, pgvector y similitud coseno vector(768)..."
docker exec -i ferreteria-ai-postgres psql -v ON_ERROR_STOP=1 -U "${AI_POSTGRES_USER}" -d "${N8N_DB_NAME}" -c "SELECT current_database();" >/dev/null

docker exec -i ferreteria-ai-postgres psql -v ON_ERROR_STOP=1 -U "${AI_POSTGRES_USER}" -d "${AI_DB_NAME}" <<'EOSQL'
SELECT extname, extversion FROM pg_extension WHERE extname = 'vector';

SELECT to_regclass('public.rag_documents') AS rag_documents_table,
       to_regclass('public.ai_conversations') AS ai_conversations_table,
       to_regclass('public.ai_messages') AS ai_messages_table;

BEGIN;
INSERT INTO rag_documents (source_key, chunk_index, content, metadata, embedding)
VALUES (
    '__verify_smoke__',
    0,
    'Documento de prueba vectorial 768 dimensiones',
    '{"source":"verify-ai-infra"}'::jsonb,
    (SELECT ('[' || string_agg('0.01', ',') || ']')::vector(768) FROM generate_series(1, 768))
);

SELECT id,
       source_key,
       1 - (embedding <=> (SELECT ('[' || string_agg('0.01', ',') || ']')::vector(768) FROM generate_series(1, 768))) AS cosine_similarity
FROM rag_documents
WHERE source_key = '__verify_smoke__';
ROLLBACK;
EOSQL

echo ""
echo "[OK] Infraestructura IA (n8n + pgvector 768d) verificada correctamente."
