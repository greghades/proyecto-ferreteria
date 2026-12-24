# Proposal: 14-n8n-pgvector-tunnel-infra

## Why

Con los 12 slices del MVP central y la suite E2E completados, el siguiente salto estratégico del proyecto (orientado a una **demo funcional en vivo** y evolución hacia producción) consiste en incorporar un **ecosistema de Asistente IA y Automatización** sobre **n8n**, **PostgreSQL con `pgvector`** (RAG), **Google Gemini** (`gemini-2.5-flash` + `text-embedding-004`) y **WhatsApp** (vía **Evolution API**):

1. Atender consultas de clientes por **WhatsApp** sobre el negocio (horarios, ubicación, políticas, métodos de pago vía RAG) y generar **cotizaciones informativas en vivo** consultando catálogo, stock y tasas reales del ERP.
2. Proveer un **asistente de chat para `ADMIN`** dentro del sistema de ferretería.
3. Incorporar un **agente de notificaciones y seguimiento en tiempo real** para que el `ADMIN` monitoree conversaciones de clientes en WhatsApp y pueda intervenir cuando haga falta.

Por la complejidad e independencia de estos componentes, el desarrollo se divide estrictamente en **4 Vertical Slices secuenciales** (sin romper el PostgreSQL transaccional del ERP ni el instalador portable Windows):

| Slice | ID de Cambio (`change-id`) | Objetivo |
| :---: | :--- | :--- |
| **14** | **`14-n8n-pgvector-tunnel-infra`** *(este cambio)* | Stack Docker separado (`n8n` + `pgvector`), inicialización de BD vectorial para Gemini (768 dims), exposición pública HTTPS gratuita para demo (**ngrok** + alternativa **túnel SSH**) y verificación base. |
| **15** | `15-rag-conocimiento-negocio-api-agente` | Pipeline RAG del negocio en `pgvector` + endpoints seguros de solo lectura/cotización en Spring Boot para `n8n` (sin exponer costos ni violar RBAC). |
| **16** | `16-agente-whatsapp-cotizaciones-n8n` | Integración **Evolution API** en Docker (QR) + workflows `n8n` con Gemini (`gemini-2.5-flash` + `text-embedding-004`), RAG y cotizaciones en vivo (USD/VES/oferta divisas 100% USD). |
| **17** | `17-asistente-admin-chat-notificaciones` | Chat asistente para `ADMIN` integrado en `frontend/` + agente de notificaciones y monitor en tiempo real de conversaciones de WhatsApp con escalamiento humano. |

Este primer cambio (**Slice 14**) construye y verifica la base operativa sobre la que se montarán los slices 15, 16 y 17.

## What Changes

- **Orquestación Docker dedicada y aislada (`docker-compose.ai.yml`):**
  - Definir un archivo Compose independiente (`docker-compose.ai.yml`) para no modificar `docker-compose.yml` (BD transaccional `ferreteria_vm` en puerto `5432`) ni afectar el empaquetado single-JAR de Windows.
  - Levantar `ai-postgres` con la imagen oficial `pgvector/pgvector:pg16`, vinculado únicamente a `127.0.0.1:5433` en el host y con volumen persistente propio.
  - Levantar `n8n` (`docker.n8n.io/n8nio/n8n`) en el puerto `5678`, conectado a `ai-postgres` para su persistencia interna, con `extra_hosts: host.docker.internal:host-gateway` para comunicarse con el backend Spring Boot local (`8080`) en slices posteriores, y red Docker dedicada (`ferreteria-ai-net`) lista para acoplar `evolution-api` en el Slice 16.
  - Incluir un perfil opcional `ngrok` (`--profile ngrok`) en `docker-compose.ai.yml` para exponer `n8n` mediante un túnel HTTPS gratuito con dominio estático (`NGROK_AUTHTOKEN` / `NGROK_DOMAIN`).
- **Inicialización SQL idempotente para `n8n` y RAG (`ai/postgres/init/`):**
  - Crear scripts de arranque SQL/shell en `ai/postgres/init/` que aprovisionen dos bases separadas en `ai-postgres`:
    1. `n8n_db` para metadatos, credenciales cifradas y ejecuciones de `n8n`.
    2. `ferreteria_ai` con la extensión `vector` (`pgvector`) habilitada, tabla `rag_documents` preparada para embeddings de **Google Gemini `text-embedding-004` (768 dimensiones)** con índice vectorial **HNSW** (`vector_cosine_ops`), y tablas base de trazabilidad conversacional (`ai_conversations`, `ai_messages`) para preparar los slices 16 y 17.
- **Exposición pública HTTPS para webhooks de demo (ngrok + túnel SSH):**
  - Crear scripts multiplataforma (`scripts/start-ai-tunnel.sh` para Linux/WSL y `scripts/start-ai-tunnel.ps1` para Windows) que permitan exponer `n8n` por HTTPS en dos modos seleccionables:
    - **Modo `ngrok` (recomendado para demo estable):** usa `NGROK_AUTHTOKEN` y dominio estático gratuito `*.ngrok-free.app` para mantener fijo `WEBHOOK_URL` entre reinicios.
    - **Modo `ssh` (cero registro / fallback):** levanta un túnel SSH reverso (`ssh -R`) hacia un servicio gratuito (`localhost.run` o `pinggy.io`) o un VPS propio parametrizable por variables de entorno.
- **Plantilla de configuración, workflow smoke-test y documentación operativa (`ai/`, `docs/ai/`):**
  - Crear `.env.ai.example` documentando todas las variables necesarias (`AI_POSTGRES_*`, `N8N_ENCRYPTION_KEY`, `N8N_WEBHOOK_URL`, `GEMINI_API_KEY`, `NGROK_AUTHTOKEN`, `NGROK_DOMAIN`, `SSH_TUNNEL_*`) y actualizar `.gitignore` para excluir `.env.ai` y datos temporales de `ai/` que puedan contener secretos.
  - Crear un workflow JSON versionado de verificación (`ai/n8n/workflows/00-health-check.json`) que exponga un webhook de prueba `GET /webhook/ai-health` y confirme conectividad entre el túnel público, `n8n` y `ai-postgres` (`pgvector`).
  - Crear la guía operativa `docs/ai/infraestructura-n8n-pgvector.md` con instrucciones paso a paso de arranque, configuración de credenciales Google Gemini en `n8n`, levantamiento del túnel HTTPS y verificación de salud.

## Capabilities

### New Capabilities

- `ai-automation-infra`: Infraestructura Docker aislada para `n8n` + PostgreSQL `pgvector` (esquema vectorial 768d para Google Gemini y tablas base de sesiones), exposición pública HTTPS para demo vía `ngrok` o túnel SSH reverso, gestión segura de secretos y workflow/guía de verificación.

### Modified Capabilities

*(Ninguna — este slice es puramente aditivo y no modifica reglas de negocio, migraciones Flyway, backend Spring Boot ni frontend React del MVP actual.)*

## Impact

- **Infraestructura Docker:** nuevo `docker-compose.ai.yml` y nueva carpeta `ai/postgres/init/` y `ai/n8n/workflows/`.
- **Configuración y seguridad:** nuevo `.env.ai.example` y actualización de `.gitignore` (permitiendo `.env.ai.example`, ignorando `.env.ai`).
- **Scripts multiplataforma:** `scripts/start-ai-tunnel.sh` y `scripts/start-ai-tunnel.ps1`.
- **Documentación:** `docs/ai/infraestructura-n8n-pgvector.md` (y registro del roadmap de slices 14–17 en `docs/mvp-backlog.md` al cerrar/aplicar).
- **Fuera de alcance en este Slice 14:**
  - NO se despliega aún `evolution-api` ni se vincula WhatsApp por QR (pertenece al **Slice 16**).
  - NO se crean aún endpoints nuevos en Spring Boot ni se ingesta el contenido de negocio/catálogo en RAG (pertenece al **Slice 15**).
  - NO se añade aún interfaz de chat ni panel de notificaciones en `frontend/` (pertenece al **Slice 17**).
  - NO se modifica `docker-compose.yml` ni la base de datos transaccional `ferreteria_vm`.
