# Tasks: 16-agente-whatsapp-cotizaciones-n8n

- [x] 1. Agregar el servicio `evolution-api` en `docker-compose.ai.yml` y sus variables (`EVOLUTION_PORT`, `EVOLUTION_API_KEY`, `EVOLUTION_INSTANCE_NAME`) en `.env.ai.example` y `.env.ai`, verificando arranque saludable en `ferreteria-ai-net`.
- [x] 2. Levantar/verificar la instancia de Evolution API y documentar la vinculación por código QR y configuración del webhook hacia `http://n8n:5678/webhook/whatsapp-agent`.
- [x] 3. Crear y validar en `n8n` (exclusivamente vía `n8n-mcp`) el workflow del Agente WhatsApp: Webhook receptor, filtro anti-bucle (`fromMe === false`), AI Agent con `gemini-2.5-flash`, memoria Postgres, herramienta RAG (`business_knowledge`), herramientas HTTP contra `/api/agent/products`, `/api/agent/rate`, `/api/agent/quote` (`X-Agent-Api-Key`) y nodo de envío por Evolution API.
- [x] 4. Probar el workflow en `n8n` vía `n8n-mcp` (simulando payloads de `messages.upsert` para consulta RAG y cotización en vivo) y verificar que no se expongan costos ni se modifique stock.
