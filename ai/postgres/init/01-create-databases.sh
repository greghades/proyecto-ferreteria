#!/usr/bin/env bash
set -euo pipefail

AI_DB="${AI_DB_NAME:-ferreteria_ai}"
EVO_DB="${EVOLUTION_DB_NAME:-evolution_db}"

echo "[ai-postgres-init] Verificando existencia de bases de datos '${AI_DB}' y '${EVO_DB}'..."
psql -v ON_ERROR_STOP=1 --username "${POSTGRES_USER}" --dbname "${POSTGRES_DB}" <<-EOSQL
    SELECT 'CREATE DATABASE "${AI_DB}"'
    WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = '${AI_DB}')\gexec
    SELECT 'CREATE DATABASE "${EVO_DB}"'
    WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = '${EVO_DB}')\gexec
EOSQL

echo "[ai-postgres-init] Bases de datos '${AI_DB}' y '${EVO_DB}' listas."
