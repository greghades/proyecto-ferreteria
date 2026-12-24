# Proposal: 16-agente-whatsapp-cotizaciones-n8n

## Qué y Por Qué
Para completar el canal de atención automatizada por WhatsApp (Fase 2, Slice 16), los clientes de la ferretería deben poder escribir por WhatsApp y recibir respuestas en lenguaje natural sobre políticas, horarios, disponibilidad de productos, tasa BCV vigente y cotizaciones exactas en vivo (USD, VES y oferta divisas 100% USD) sin intervención manual y sin comprometer la seguridad ni el inventario del ERP.

## Alcance
- **Incluido:**
  - Servicio `evolution-api` en `docker-compose.ai.yml` (junto con sus variables en `.env.ai.example`) dentro de la red aislada `ferreteria-ai-net`, con vinculación por código QR y webhook apuntando a `n8n`.
  - Workflow principal de agente WhatsApp en `n8n` (creado, validado y probado exclusivamente vía `n8n-mcp`) con:
    - Webhook receptor de eventos `messages.upsert` desde Evolution API (filtrando mensajes propios `fromMe`, estados y mensajes no textuales/vacíos).
    - Agente IA con Google Gemini (`gemini-2.5-flash`) y memoria conversacional en PostgreSQL (`ferreteria_ai`).
    - Herramienta RAG (`Postgres PGVector Store` en modo `retrieve-as-tool` sobre `business_knowledge` con `models/gemini-embedding-001` / 768 dims).
    - Herramientas HTTP (`httpRequestTool`) hacia la API segura del backend (`/api/agent/products`, `/api/agent/rate`, `/api/agent/quote`) usando la cabecera `X-Agent-Api-Key`.
    - Envío de respuesta al cliente mediante Evolution API (`/message/sendText/{instance}`).
  - Validación de punta a punta del flujo (webhook de prueba, consulta RAG, consulta de catálogo/tasa/cotización y respuesta formateada).
- **Excluido:**
  - Chat de administrador en `frontend/` y monitor en tiempo real con escalamiento humano (corresponde al slice `17-asistente-admin-chat-notificaciones`).
  - Creación de ventas reales, descuentos manuales o modificación de `product_stock` desde WhatsApp.
