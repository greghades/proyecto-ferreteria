# Design: 16-agente-whatsapp-cotizaciones-n8n

## Arquitectura

1. **Infraestructura Docker (`docker-compose.ai.yml` + `.env.ai.example`):**
   - Agregar servicio `evolution-api` (imagen `evoapicloud/evolution-api:latest` o `atendai/evolution-api:v2.2.3`) conectado a `ferreteria-ai-net`, usando `ai-postgres` (o su propia BD/esquema en `ai-postgres` / volumen `evolution_instances`) y expuesto localmente en `127.0.0.1:${EVOLUTION_PORT:-8081}:8080`.
   - Configurar `AUTHENTICATION_API_KEY=${EVOLUTION_API_KEY}` y webhook global/por instancia hacia `http://n8n:5678/webhook/whatsapp-agent`.

2. **Workflow `n8n` (desarrollado y validado exclusivamente vía `n8n-mcp`):**
   - **Trigger:** `Webhook` (`POST /whatsapp-agent`).
   - **Filtrado y normalización:** Nodo `IF` / `Code` que valida `event === 'messages.upsert'`, `!data.key.fromMe`, chat individual (`@s.whatsapp.net`) y extrae `remoteJid`, `text`, `instance`.
   - **Agente IA (`@n8n/n8n-nodes-langchain.agent`):**
     - **Chat Model:** `Google Gemini Chat Model` (`gemini-2.5-flash`, credencial `Google Gemini(PaLM) Api account`).
     - **Memory:** `Postgres Chat Memory` usando credencial `Postgres account` (sesión por `remoteJid`).
     - **Tool 1 (RAG):** `Postgres PGVector Store` (`mode: retrieve-as-tool`, tabla `business_knowledge`) con `Embeddings Google Gemini` (`models/gemini-embedding-001`).
     - **Tool 2..4 (API ERP):** Nodos `HTTP Request Tool` apuntando a:
       - `GET http://host.docker.internal:8080/api/agent/products?q={query}`
       - `GET http://host.docker.internal:8080/api/agent/rate`
       - `POST http://host.docker.internal:8080/api/agent/quote`
       Todos enviando la cabecera `X-Agent-Api-Key`.
   - **Salida:** Nodo `HTTP Request` hacia `POST http://evolution-api:8080/message/sendText/{{ $json.instance }}` con header `apikey` y body `{ "number": "...", "text": "..." }`.
