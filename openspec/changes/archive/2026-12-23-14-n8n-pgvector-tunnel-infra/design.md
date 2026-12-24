# Design: 14-n8n-pgvector-tunnel-infra

## 1. Arquitectura General del Stack IA (Aislado del ERP)

Para proteger la estabilidad del ERP en producción local (Windows single-JAR + PostgreSQL nativo) y del entorno de desarrollo actual (`docker-compose.yml` en puerto `5432`), el stack de automatización IA corre en un **Docker Compose separado** (`docker-compose.ai.yml`) sobre su propia red `ferreteria-ai-net`:

```
Internet (Demo / Webhooks WhatsApp futuros)
        │
        ▼  HTTPS (Opción A: ngrok --profile ngrok  |  Opción B: Túnel SSH -R)
┌───────────────────────────────────────────────────────────────────────────┐
│  docker-compose.ai.yml  (Red: ferreteria-ai-net)                          │
│                                                                           │
│  ┌─────────────────────┐        ┌──────────────────────────────────────┐  │
│  │  ngrok (opcional)   │───────►│  n8n (puerto 5678)                   │  │
│  │  profile: ngrok     │        │  - DB interna: ai-postgres/n8n_db    │  │
│  └─────────────────────┘        │  - WEBHOOK_URL: https://<publica>    │  │
│                                 │  - extra_hosts: host.docker.internal │  │
│  [Slice 16: evolution-api]      └──────────┬───────────────────┬───────┘  │
│  (se acopla a esta misma red)              │                   │          │
│                                            ▼                   │          │
│                           ┌──────────────────────────────┐     │          │
│                           │  ai-postgres (127.0.0.1:5433)│     │          │
│                           │  pgvector/pgvector:pg16      │     │          │
│                           │  - DB 1: n8n_db              │     │          │
│                           │  - DB 2: ferreteria_ai       │     │          │
│                           │    · ext: vector (pgvector)  │     │          │
│                           │    · rag_documents (768d)    │     │          │
│                           │    · ai_conversations        │     │          │
│                           │    · ai_messages             │     │          │
│                           └──────────────────────────────┘     │          │
└────────────────────────────────────────────────────────────────┼──────────┘
                                                                 │ HTTP (Slices 15-17)
                                                                 ▼
                                               Host: Spring Boot ERP (:8080)
                                               + PostgreSQL ERP (:5432) [INTACTO]
```

## 2. Decisiones Técnicas Clave

### 2.1 Separación de Bases de Datos y Puertos
- **Puerto `127.0.0.1:5433:5432`** para `ai-postgres`: evita colisiones con el PostgreSQL del ERP (`5432`) y restringe el acceso únicamente a `localhost` (nunca expuesto directamente a la LAN o Internet).
- **Dos bases lógicas dentro de `ai-postgres`:**
  - `n8n_db`: gestionada exclusivamente por `n8n` (tablas de workflows, credenciales cifradas con `N8N_ENCRYPTION_KEY`, historial de ejecuciones). Evita mezclar migraciones internas de `n8n` con tablas de negocio/RAG.
  - `ferreteria_ai`: base dedicada a RAG y memoria/seguimiento conversacional.
- **Inicialización vía `ai/postgres/init/`:** Docker ejecuta scripts en `/docker-entrypoint-initdb.d/` al inicializar el volumen por primera vez. Se estructurará en:
  - `01-create-databases.sh`: crea `ferreteria_ai` si no existe (mientras `POSTGRES_DB=n8n_db` crea `n8n_db`).
  - `02-init-ferreteria-ai.sql`: se ejecuta sobre `ferreteria_ai` para habilitar `CREATE EXTENSION IF NOT EXISTS vector;` y crear el esquema inicial.

### 2.2 Esquema Vectorial para Google Gemini (`text-embedding-004`)
El modelo de embeddings seleccionado es **Google Gemini `text-embedding-004`**, cuyos vectores son de **768 dimensiones**.
Para mantener compatibilidad directa tanto con consultas SQL directas como con el nodo oficial **PGVector Vector Store** de `n8n`, se crea en `ferreteria_ai`:

```sql
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS rag_documents (
    id BIGSERIAL PRIMARY KEY,
    source_key VARCHAR(150) NOT NULL,
    chunk_index INTEGER NOT NULL DEFAULT 0,
    content TEXT NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    embedding vector(768) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (source_key, chunk_index)
);

CREATE INDEX IF NOT EXISTS idx_rag_documents_embedding_hnsw
    ON rag_documents USING hnsw (embedding vector_cosine_ops);

CREATE INDEX IF NOT EXISTS idx_rag_documents_metadata_gin
    ON rag_documents USING gin (metadata);
```

- **Por qué índice HNSW en lugar de IVFFlat:** HNSW funciona correctamente aunque se cree sobre una tabla vacía durante el aprovisionamiento inicial (IVFFlat requiere datos previos para calcular centroides de listas y degrada el recall si se crea vacío).
- **Tablas base conversacionales (preparación para Slices 16 y 17):**
  - `ai_conversations` (`id`, `channel` [`WHATSAPP` | `ADMIN_CHAT`], `external_contact_id`, `contact_name`, `status` [`BOT_ACTIVE` | `NEEDS_HUMAN` | `HUMAN_HANDLING` | `CLOSED`], `last_message_at`, `created_at`).
  - `ai_messages` (`id`, `conversation_id`, `sender_role` [`USER` | `ASSISTANT` | `ADMIN` | `SYSTEM`], `body`, `metadata JSONB`, `created_at`).
  - Mantener estas tablas en `ferreteria_ai` permite que `n8n` persista cada interacción desde el Slice 16 y que el monitor de notificaciones del Slice 17 las consulte en tiempo real sin contaminar el esquema contable/inventario de `ferreteria_vm`.

### 2.3 Estrategia Dual de Túnel Público HTTPS (Demo)
Para recibir webhooks externos (y pruebas en vivo de demo) sin contratar infraestructura paga:

1. **Modo `ngrok` (Opción recomendada para la demo):**
   - El plan gratuito de `ngrok` ofrece **1 dominio estático permanente** (`https://<tu-subdominio>.ngrok-free.app`).
   - Esto evita que `N8N_WEBHOOK_URL` cambie cada vez que se reinicia el túnel.
   - Se integra como servicio opcional en `docker-compose.ai.yml` bajo `profiles: ["ngrok"]` (imagen oficial `ngrok/ngrok:latest` apuntando a `http://n8n:5678`) y también soportado desde `scripts/start-ai-tunnel.sh` / `.ps1`.
2. **Modo `ssh` (Fallback sin cuenta o hacia VPS propio):**
   - Los scripts `scripts/start-ai-tunnel.sh` (Linux/WSL) y `scripts/start-ai-tunnel.ps1` (Windows) permiten lanzar:
     - Proveedor gratuito sin registro (por defecto `ssh -o ServerAliveInterval=30 -R 80:localhost:5678 nokey@localhost.run`), o
     - VPS propio si se configuran `SSH_TUNNEL_HOST`, `SSH_TUNNEL_USER`, `SSH_TUNNEL_REMOTE_PORT`.
   - El script advierte al operador actualizar `N8N_WEBHOOK_URL` en `.env.ai` y recrear el contenedor `n8n` si la URL pública generada cambia.

### 2.4 Seguridad del Stack n8n Expuesto por Túnel
Al abrir un túnel HTTPS público hacia `n8n`, se aplican medidas mínimas desde el día 1:
- `N8N_ENCRYPTION_KEY` obligatoria (definida en `.env.ai`, sin valor por defecto débil en el repo).
- Panel de `n8n` protegido con la cuenta de propietario obligatoria y `N8N_SECURE_COOKIE` configurable (`true` detrás de HTTPS público, `false` solo si se prueba estrictamente en `http://localhost` sin HTTPS).
- `N8N_DIAGNOSTICS_ENABLED=false` y `N8N_PERSONALIZATION_ENABLED=false` para reducir ruido y tráfico externo innecesario.
- `TZ=America/Caracas` y `GENERIC_TIMEZONE=America/Caracas` para coherencia horaria con la ferretería en Venezuela.
- Preparación de `.env.ai.example` con `GEMINI_API_KEY` (usada al configurar la credencial de Google Gemini en `n8n` para los slices 15 y 16) y `AI_WEBHOOK_SECRET` (encabezado compartido para autenticar webhooks internos en slices posteriores).

### 2.5 Workflow Smoke-Test Versionado
Se incluirá `ai/n8n/workflows/00-health-check.json` (importable en 1 paso desde la UI de `n8n`) con:
- Nodo `Webhook` (`GET /webhook/ai-health`).
- Nodo `Postgres` ejecutando una consulta de lectura simple sobre `ferreteria_ai` (`SELECT current_database() AS db, extversion AS pgvector_version, NOW() AS server_time FROM pg_extension WHERE extname = 'vector';`).
- Nodo `Respond to Webhook` devolviendo JSON `{ "status": "ok", "service": "ferreteria-ai-n8n", ... }`.

## 3. Riesgos y Mitigaciones

| Riesgo | Mitigación |
| :--- | :--- |
| URL efímera en túnel gratuito rompe webhooks al reiniciar | Priorizar dominio estático gratuito de `ngrok` (`NGROK_DOMAIN`) y documentar reinicio limpio de `n8n` cuando cambie `N8N_WEBHOOK_URL`. |
| Fuga de llaves (`GEMINI_API_KEY`, `NGROK_AUTHTOKEN`, `N8N_ENCRYPTION_KEY`) en Git | `.env.ai` bloqueado en `.gitignore`; `.env.ai.example` solo con placeholders; los workflows exportados en `ai/n8n/workflows/` nunca guardan credenciales reales (solo referencias por nombre). |
| Conflicto de puertos con el ERP actual | `ai-postgres` en `127.0.0.1:5433`, `n8n` en `5678`, `ngrok` UI inspector en `127.0.0.1:4040`; ERP sigue libre en `5432` y `8080`. |
| Diferencias Linux/WSL vs. Windows | `extra_hosts: host.docker.internal:host-gateway` funciona en ambos; scripts de túnel provistos en `.sh` y `.ps1`. |

## 4. Plan de Verificación del Slice 14

1. Validar sintaxis del archivo Compose (`docker compose -f docker-compose.ai.yml --env-file .env.ai.example config`).
2. Levantar el stack local (`ai-postgres` + `n8n`) y confirmar healthchecks `healthy` sin interferir con `docker-compose.yml` (`5432`).
3. Ejecutar verificación SQL en `ferreteria_ai`: comprobar extensión `vector`, existencia de `rag_documents`, `ai_conversations`, `ai_messages` y ejecutar una inserción + consulta de distancia coseno (`<=>`) con vectores de 768 dimensiones (con rollback/limpieza).
4. Verificar `GET http://localhost:5678/healthz` (`200 OK`).
5. Verificar sintaxis y ejecución de `scripts/start-ai-tunnel.sh` (y validación sintáctica de `scripts/start-ai-tunnel.ps1`) + prueba de respuesta del túnel si hay credenciales/conectividad disponible en el entorno.
