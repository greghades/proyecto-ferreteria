# Design: 17-asistente-admin-chat-notificaciones

## Context

Los slices 14, 15 y 16 dejaron operativos el stack Docker IA (`n8n`, `pgvector`, `evolution-api`), la tabla vectorial `rag_documents`, el filtro `AgentApiKeyFilter` (`/api/agent/**` con `X-Agent-Api-Key`) y el workflow `Agente WhatsApp Cotizaciones` (`kRz6mHtzTunOSLuN`). Ver `proposal.md` para la motivación.

Restricción clave: el ERP (`backend/` + `frontend/`) debe seguir operando y pasando `mvn test` / `npm run build` aunque el stack Docker IA (`n8n`, `ai-postgres`, `evolution-api`) esté apagado o en modo portable Windows LAN.

## Goals / Non-Goals

**Goals:**
- Mantener al navegador (`frontend/`) comunicándose únicamente con `backend/` vía JWT (`ROLE_ADMIN`), sin exponer `EVOLUTION_API_KEY`, `AGENT_API_KEY` ni `AI_WEBHOOK_SECRET`.
- Persistir conversaciones WhatsApp, mensajes y notificaciones en PostgreSQL del ERP (`V9__init_ai_admin_and_notifications.sql`) para consultas rápidas, filtros y tests deterministas.
- Orquestar toda la lógica de Gemini, RAG, cron de notificaciones y envío por Evolution API dentro de `n8n` (creado y validado exclusivamente vía `n8n-mcp`).

**Non-Goals:**
- WebSockets/SSE complejos en Spring Boot: el monitor en tiempo real usará polling ligero (ej. cada 5 s) mientras la pestaña `/asistente` esté activa, y polling de conteo de notificaciones en `AppShell` (ej. cada 30 s) solo para `ADMIN`.
- Conexión directa de `backend/` a `ai-postgres` (puerto 5434): se evita acoplar el arranque de Spring Boot a un segundo servidor PostgreSQL.
- Modificación de stock, ventas o precios desde el chat o monitor.

## Decisions

1. **Persistencia de conversaciones y notificaciones en `ferreteria_vm` (Flyway `V9`):**
   - *Decisión:* Crear tablas `whatsapp_conversations`, `whatsapp_messages` y `admin_notifications` en `V9__init_ai_admin_and_notifications.sql`.
   - *Alternativa descartada:* Consultar `ai_conversations` en `ferreteria_ai` (`5434`) con un segundo `DataSource`. Se descartó porque rompería la portabilidad del ERP sin Docker IA y complicaría `mvn test` con H2/Postgres único.

2. **Patrón BFF en Spring Boot (`/api/admin/ai/**`) + Webhook Push desde `n8n` (`/api/agent/**`):**
   - *Decisión:* `backend/` expone `/api/admin/ai/**` (protegido con `.hasRole("ADMIN")` en `SecurityConfig`) y llama a `n8n` por `RestClient` usando `app.ai.n8n-base-url` (default `http://localhost:5678`) y `app.ai.webhook-secret`. A su vez, `n8n` empuja mensajes WhatsApp y alertas a `/api/agent/whatsapp/messages` y `/api/agent/notifications` usando `X-Agent-Api-Key`.
   - *Alternativa descartada:* Llamar a `n8n` o `evolution-api` directo desde React. Se descartó porque expondría API keys en el cliente y violaría el control de acceso centralizado.

3. **Workflows en `n8n` vía `n8n-mcp`:**
   - **Workflow 1 — `Asistente Admin Chat`:** Webhook `POST /webhook/admin-assistant` → valida `X-Webhook-Secret` → AI Agent (`gemini-2.5-flash`) + Postgres Chat Memory + RAG (`business_knowledge`) + HTTP Tools (`/api/agent/products`, `/api/agent/rate`, `/api/agent/admin-summary`) → responde JSON `{ reply }`.
   - **Workflow 2 — `Agente Notificaciones Admin`:** Schedule Trigger (ej. cada 30 min) → consulta `/api/agent/admin-summary` → evalúa stock bajo y CxC/CxP por vencer/vencidas → publica en `POST /api/agent/notifications`.
   - **Workflow 3 — `Envio Humano WhatsApp`:** Webhook `POST /webhook/whatsapp-human-reply` → valida `X-Webhook-Secret` → `POST http://evolution-api:8080/message/sendText/{instance}` con `EVOLUTION_API_KEY`.
   - **Actualización `Agente WhatsApp Cotizaciones` (`kRz6mHtzTunOSLuN`):** Al recibir `messages.upsert` (`fromMe === false`), llama primero a `POST /api/agent/whatsapp/messages` (registrando `USER` y obteniendo `status`); si `status === 'HUMAN_HANDLING'`, termina sin responder; si detecta solicitud de humano (ej. palabras clave o tool/instrucción), marca `NEEDS_HUMAN` y notifica; al responder el bot, registra `ASSISTANT` en `/api/agent/whatsapp/messages`.

4. **Frontend exclusivo `ADMIN` (`/asistente`):**
   - *Decisión:* Agregar enlace "Asistente IA" en `AppShell.tsx` visible solo si `isAdmin`, badge de notificaciones no leídas en la cabecera, y ruta `frontend/src/routes/asistente.tsx` envuelta en `<AdminOnly>`.

## Risks / Trade-offs

- **[`n8n` apagado al usar Chat Admin o Responder WhatsApp]** → El backend captura excepciones de `RestClient` con timeout corto (ej. 15 s para chat, 5 s para envío) y devuelve `502/503` legible sin crashear ni perder mensajes ya guardados.
- **[Duplicación de notificaciones en ejecuciones periódicas del cron]** → `POST /api/agent/notifications` acepta un `dedupeKey` (ej. `LOW_STOCK:2026-12-24` o `AR_DUE:<id>`) para ignorar alertas repetidas mientras exista una equivalente no leída.
- **[Escalamiento humano en WhatsApp]** → Si el `ADMIN` responde manualmente mientras `n8n` está en `BOT_ACTIVE`, el backend pasa automáticamente la conversación a `HUMAN_HANDLING` antes de disparar el envío.
