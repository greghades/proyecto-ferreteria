# Tareas de Implementación: 14-n8n-pgvector-tunnel-infra

> Orden de ejecución: **Entorno y Seguridad → Inicialización `pgvector` → Docker Compose IA → Scripts de Túnel HTTPS y Workflow Smoke-Test → Documentación y Verificación** (sin modificar `docker-compose.yml`, backend Spring Boot ni frontend React).

## 1. Configuración de Entorno y Protección de Secretos

- [x] 1.1 Crear `.env.ai.example` en la raíz del proyecto con placeholders documentados para `ai-postgres` (`AI_POSTGRES_USER`, `AI_POSTGRES_PASSWORD`, `AI_POSTGRES_PORT=5433`, `N8N_DB_NAME=n8n_db`, `AI_DB_NAME=ferreteria_ai`), `n8n` (`N8N_PORT=5678`, `N8N_ENCRYPTION_KEY`, `N8N_HOST`, `N8N_PROTOCOL`, `N8N_WEBHOOK_URL`, `N8N_SECURE_COOKIE`, `GENERIC_TIMEZONE=America/Caracas`), Google Gemini (`GEMINI_API_KEY`, `GEMINI_CHAT_MODEL=gemini-2.5-flash`, `GEMINI_EMBEDDING_MODEL=text-embedding-004`) y túnel público (`NGROK_AUTHTOKEN`, `NGROK_DOMAIN`, `SSH_TUNNEL_HOST`, `SSH_TUNNEL_USER`, `SSH_TUNNEL_REMOTE_PORT`).
- [x] 1.2 Actualizar `.gitignore` para permitir `.env.ai.example` mientras se ignora `.env.ai` y cualquier respaldo/dato temporal local bajo `ai/data/`.

## 2. Inicialización Idempotente de PostgreSQL + `pgvector`

- [x] 2.1 Crear `ai/postgres/init/01-create-databases.sh` para crear la base de datos `ferreteria_ai` de forma idempotente junto a la base principal `n8n_db` al iniciar `ai-postgres`.
- [x] 2.2 Crear `ai/postgres/init/02-init-ferreteria-ai.sql` (y ejecutarlo sobre `ferreteria_ai` desde el script de arranque) habilitando `CREATE EXTENSION IF NOT EXISTS vector;` y creando:
  - `rag_documents` (`id`, `source_key`, `chunk_index`, `content`, `metadata JSONB`, `embedding vector(768)`, `created_at`, `updated_at`, índice HNSW `vector_cosine_ops` e índice GIN sobre `metadata`).
  - `ai_conversations` y `ai_messages` para trazabilidad de sesiones WhatsApp/`ADMIN` en los slices 16 y 17.

## 3. Orquestación Docker Aislada (`docker-compose.ai.yml`)

- [x] 3.1 Crear `docker-compose.ai.yml` con:
  - Servicio `ai-postgres` (`pgvector/pgvector:pg16`, bind `127.0.0.1:${AI_POSTGRES_PORT:-5433}:5432`, volumen `ai_pgdata`, montaje read-only de `./ai/postgres/init:/docker-entrypoint-initdb.d:ro`, healthcheck `pg_isready`).
  - Servicio `n8n` (`docker.n8n.io/n8nio/n8n:1.88.0` o tag estable equivalente, puerto `${N8N_PORT:-5678}:5678`, `DB_TYPE=postgresdb` apuntando a `ai-postgres`/`n8n_db`, `N8N_ENCRYPTION_KEY`, `WEBHOOK_URL`, `GENERIC_TIMEZONE=America/Caracas`, `extra_hosts: ["host.docker.internal:host-gateway"]`, volumen `ai_n8n_data`, `depends_on: ai-postgres` con `condition: service_healthy`, healthcheck sobre `/healthz`).
  - Servicio opcional `ngrok` (`ngrok/ngrok:latest`, `profiles: ["ngrok"]`, reenviando tráfico a `http://n8n:5678` con soporte opcional de `--url=${NGROK_DOMAIN}` y panel inspector en `127.0.0.1:4040`).
  - Red dedicada `ferreteria-ai-net` preparada para acoplar `evolution-api` en el Slice 16.

## 4. Scripts de Túnel Público y Workflow de Verificación

- [x] 4.1 Crear `scripts/start-ai-tunnel.sh` (Linux/WSL) y `scripts/start-ai-tunnel.ps1` (Windows PowerShell) soportando modo `ngrok` (Docker profile o binario local) y modo `ssh` (túnel reverso `ssh -R` hacia `localhost.run` por defecto o VPS configurado vía variables `SSH_TUNNEL_*`), con pre-chequeo de `http://localhost:5678/healthz` y recordatorio claro de `N8N_WEBHOOK_URL`.
- [x] 4.2 Crear el workflow JSON versionado `ai/n8n/workflows/00-health-check.json` (sin credenciales hardcodeadas) con `Webhook (GET /webhook/ai-health)` → consulta SQL `pgvector` en `ferreteria_ai` → `Respond to Webhook` JSON.
- [x] 4.3 Crear script de verificación rápida `scripts/verify-ai-infra.sh` (y guía equivalente) que valide contenedores `healthy`, extensión `vector` + prueba de similitud coseno `vector(768)` en `ferreteria_ai` y respuesta `200 OK` de `n8n /healthz`.

## 5. Documentación Operativa y Verificación Final

- [x] 5.1 Crear `docs/ai/infraestructura-n8n-pgvector.md` documentando:
  - Requisitos previos (Docker Desktop / Docker Engine) y creación de `.env.ai` desde `.env.ai.example`.
  - Arranque/parada/reseteo del stack aislado sin tocar el ERP.
  - Configuración inicial de la credencial de Google Gemini (`gemini-2.5-flash` / `text-embedding-004`) y de PostgreSQL (`ferreteria_ai`) dentro de `n8n`.
  - Cómo activar el túnel HTTPS gratuito para la demo (`ngrok` con dominio estático gratuito y alternativa `ssh -R`) e importar/probar `00-health-check.json`.
- [x] 5.2 Verificar la configuración (`docker compose -f docker-compose.ai.yml --env-file .env.ai.example config`), levantar el stack en el entorno local, ejecutar `scripts/verify-ai-infra.sh` validando `pgvector` (768 dims) y `n8n /healthz`, y comprobar que los tests existentes de backend/frontend no se vieron afectados.

## Workflow follow-up

- Al completar y verificar `14-n8n-pgvector-tunnel-infra`, actualizar `docs/mvp-backlog.md` incorporando la Fase 2 (Slices 14–17) con el Slice 14 marcado como `Completado`, archivar el cambio en `openspec/changes/archive/` y sincronizar `openspec/specs/ai-automation-infra/spec.md`.
