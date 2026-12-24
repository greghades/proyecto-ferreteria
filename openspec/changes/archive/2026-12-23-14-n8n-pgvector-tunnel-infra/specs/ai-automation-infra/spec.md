# Spec Delta: ai-automation-infra

## Purpose

Define la infraestructura Docker aislada de automatización e inteligencia artificial del proyecto (`n8n` + PostgreSQL con `pgvector`), la inicialización idempotente del esquema vectorial compatible con Google Gemini (`text-embedding-004`, 768 dimensiones), la exposición pública HTTPS para webhooks de demo mediante `ngrok` o túnel SSH reverso, y los controles mínimos de seguridad y verificación operativa.

## ADDED Requirements

### Requirement: Stack Docker aislado para n8n y PostgreSQL con pgvector
El proyecto SHALL proveer un stack Docker dedicado (`docker-compose.ai.yml`) que ejecute `n8n` y una instancia independiente de PostgreSQL con `pgvector` (`pgvector/pgvector:pg16`), aislado del PostgreSQL transaccional del ERP (`docker-compose.yml`, puerto `5432`) y del instalador portable de Windows.

#### Scenario: Arranque independiente sin colisiones con el ERP local
- **WHEN** se levanta el stack con `docker compose -f docker-compose.ai.yml --env-file .env.ai up -d` mientras el PostgreSQL del ERP (`5432`) y el backend Spring Boot (`8080`) están en ejecución
- **THEN** el servicio `ai-postgres` queda saludable en `127.0.0.1:5433` (sin exponerse en `0.0.0.0`), el servicio `n8n` queda saludable respondiendo `200 OK` en `http://localhost:5678/healthz`, ambos comparten la red dedicada `ferreteria-ai-net` y los volúmenes persistentes quedan separados de `pgdata` del ERP

#### Scenario: Conectividad preparada hacia el backend local de la ferretería
- **WHEN** un flujo dentro del contenedor `n8n` necesita consultar la API local del ERP en el host (slices 15–17)
- **THEN** `n8n` dispone de mapeo `host.docker.internal:host-gateway` configurado en `docker-compose.ai.yml` para alcanzar `http://host.docker.internal:8080/api/health` sin acoplar el stack IA al ciclo de vida del backend

### Requirement: Inicialización idempotente de PostgreSQL pgvector para n8n y RAG con Google Gemini
El contenedor `ai-postgres` SHALL inicializar automáticamente dos bases de datos separadas (`n8n_db` para el motor de `n8n` y `ferreteria_ai` para conocimiento RAG y trazabilidad conversacional) con la extensión `pgvector` activa y esquema compatible con embeddings de 768 dimensiones de Google Gemini (`text-embedding-004`).

#### Scenario: Creación automática de bases, extensión vector y tabla RAG
- **WHEN** `ai-postgres` inicia por primera vez con un volumen limpio
- **THEN** existen las bases `n8n_db` y `ferreteria_ai`, la extensión `vector` está instalada en `ferreteria_ai`, existe la tabla `rag_documents` con columnas `id`, `source_key`, `content`, `metadata JSONB`, `embedding vector(768)` e índice HNSW con operador `vector_cosine_ops`, y existen las tablas base `ai_conversations` y `ai_messages` para futuras conversaciones de clientes y `ADMIN`

#### Scenario: Validación operativa de búsqueda vectorial de 768 dimensiones
- **WHEN** se ejecuta una consulta de prueba de similitud coseno (`<=>`) sobre `rag_documents` en `ferreteria_ai` con vectores de dimensión 768
- **THEN** PostgreSQL ejecuta la inserción y consulta de distancia coseno sin errores de extensión ni incompatibilidad de dimensiones

### Requirement: Exposición pública HTTPS gratuita para webhooks de demo (ngrok y túnel SSH)
El proyecto SHALL soportar la exposición pública HTTPS de `n8n` necesaria para recibir webhooks externos en la demo mediante dos opciones configurables sin costo fijo: `ngrok` (con soporte de perfil Docker opcional y dominio estático gratuito) y túnel SSH reverso (`ssh -R`).

#### Scenario: Exposición mediante ngrok en Docker o CLI local
- **WHEN** el operador configura `NGROK_AUTHTOKEN` (y opcionalmente `NGROK_DOMAIN`) en `.env.ai` y levanta el perfil `--profile ngrok` o ejecuta `scripts/start-ai-tunnel.sh ngrok` / `scripts/start-ai-tunnel.ps1 -Mode ngrok`
- **THEN** el tráfico HTTPS público se redirige al puerto `5678` de `n8n` y `n8n` publica sus URLs de webhook usando el `N8N_WEBHOOK_URL` configurado

#### Scenario: Exposición mediante túnel SSH reverso como alternativa sin cuenta
- **WHEN** el operador ejecuta `scripts/start-ai-tunnel.sh ssh` o `scripts/start-ai-tunnel.ps1 -Mode ssh` (usando el proveedor gratuito por defecto o un VPS propio configurado por variables `SSH_TUNNEL_*`)
- **THEN** se abre un túnel SSH reverso hacia `localhost:5678` mostrando la URL HTTPS pública generada y las instrucciones para reflejarla en `N8N_WEBHOOK_URL`

### Requirement: Seguridad mínima, gestión de secretos y verificación reproducible
Toda credencial o llave de cifrado del stack IA SHALL gestionarse mediante archivos de entorno ignorados por Git, con verificación automatizable de salud y guía operativa clara para Linux/WSL y Windows.

#### Scenario: Protección de secretos en el repositorio
- **WHEN** se revisa el estado de Git del proyecto tras configurar el entorno local
- **THEN** `.env.ai.example` está versionado con valores placeholder (incluyendo `N8N_ENCRYPTION_KEY`, credenciales `AI_POSTGRES_*`, `GEMINI_API_KEY` y parámetros de túnel), mientras `.env.ai` permanece estrictamente ignorado por `.gitignore`

#### Scenario: Verificación de extremo a extremo de la infraestructura base
- **WHEN** el operador importa/activa el workflow versionado `ai/n8n/workflows/00-health-check.json` y solicita su endpoint webhook a través de la URL local o pública del túnel HTTPS
- **THEN** `n8n` responde `200 OK` en JSON confirmando estado operativo de `n8n`, conectividad con `ferreteria_ai` (`pgvector` disponible) y marca de tiempo actual
