#!/usr/bin/env bash
set -euo pipefail

AI_DB="${AI_DB_NAME:-ferreteria_ai}"

echo "[ai-postgres-init] Verificando existencia de base de datos '${AI_DB}'..."
psql -v ON_ERROR_STOP=1 --username "${POSTGRES_USER}" --dbname "${POSTGRES_DB}" <<-EOSQL
    SELECT 'CREATE DATABASE "${AI_DB}"'
    WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = '${AI_DB}')\gexec
EOSQL

echo "[ai-postgres-init] Base de datos '${AI_DB}' lista."
