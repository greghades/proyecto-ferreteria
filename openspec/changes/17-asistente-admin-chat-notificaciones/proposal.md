# Proposal: 17-asistente-admin-chat-notificaciones

## Why

Con el canal de WhatsApp y el pipeline RAG ya operativos (Slices 15 y 16), el administrador de la ferretería necesita interactuar con su propio asistente IA desde el ERP para consultar métricas y conocimiento operativo sin salir de la aplicación, recibir notificaciones proactivas (stock bajo, vencimientos CxP/CxC, escalamientos) y supervisar o tomar el control humano de conversaciones de WhatsApp en tiempo real cuando un cliente requiera atención personalizada.

## What Changes

- **Migración Flyway (`V9`) en `backend/`:** Tablas para trazabilidad local de conversaciones WhatsApp (`whatsapp_conversations`, `whatsapp_messages` con estados `BOT_ACTIVE`, `NEEDS_HUMAN`, `HUMAN_HANDLING`, `CLOSED`) y notificaciones administrativas (`admin_notifications` con estado leído/no leído y severidad).
- **API REST en `backend/` (exclusiva `ADMIN`, más webhook interno `X-Agent-Api-Key`):**
  - Endpoints `/api/admin/ai/**` protegidos con `ROLE_ADMIN` (`403 Forbidden` para `OPERATOR`):
    - Chat asistente Admin (`POST /api/admin/ai/chat`) actuando como BFF hacia `n8n` (sin exponer secretos al navegador).
    - Monitor de conversaciones WhatsApp (`GET /api/admin/ai/conversations`, `GET /api/admin/ai/conversations/{id}/messages`), respuesta humana (`POST /api/admin/ai/conversations/{id}/reply` vía `n8n`/Evolution API pasando a `HUMAN_HANDLING`), devolución al bot (`POST /api/admin/ai/conversations/{id}/release` → `BOT_ACTIVE`) y cierre (`POST /api/admin/ai/conversations/{id}/close`).
    - Centro de notificaciones (`GET /api/admin/ai/notifications`, `POST /api/admin/ai/notifications/{id}/read`, `POST /api/admin/ai/notifications/read-all`).
  - Endpoints internos en `/api/agent/**` (autenticados con `X-Agent-Api-Key`) para que `n8n` registre mensajes/escalamientos de WhatsApp, consulte métricas ejecutivas de solo lectura para el Admin Chat (`/api/agent/admin-summary`) y publique alertas proactivas (`/api/agent/notifications`).
- **Workflows `n8n` (creados, validados y probados exclusivamente vía `n8n-mcp`):**
  - Workflow **Asistente Admin**: Webhook autenticado que invoca a Gemini (`gemini-2.5-flash`) con acceso a RAG (`business_knowledge`) y herramientas HTTP (`/api/agent/products`, `/api/agent/rate`, `/api/agent/admin-summary`).
  - Workflow **Agente de Notificaciones**: Cron/disparador en `n8n` que evalúa alertas de stock bajo, cuentas por cobrar/pagar próximas a vencer o vencidas y las envía al backend (`/api/agent/notifications`).
  - Actualización del workflow **Agente WhatsApp Cotizaciones** (Slice 16): registrar cada turno (`USER`/`ASSISTANT`) en el backend, detectar solicitudes de escalamiento humano (`NEEDS_HUMAN`) y pausar las respuestas automáticas del bot mientras la conversación esté en `HUMAN_HANDLING`.
  - Endpoint/webhook de envío humano en `n8n` para despachar respuestas del `ADMIN` hacia Evolution API.
- **Interfaz en `frontend/` (visible solo para `ADMIN`):**
  - Nueva ruta `/asistente` (o sección en `AppShell` protegida con `AdminOnly`) con tres pestañas/paneles: **Chat Asistente**, **Monitor WhatsApp** (lista de conversaciones con filtro por estado, historial en vivo con polling, caja de respuesta humana y botones *Tomar control* / *Devolver al bot* / *Cerrar*) y **Notificaciones** (campana/badge en cabecera con conteo de no leídas).

## Capabilities

### New Capabilities
- `admin-ai-assistant`: Chat asistente exclusivo para `ADMIN` en `frontend/` conectado vía BFF en Spring Boot a `n8n` + Gemini + herramientas de consulta ejecutiva y RAG.
- `ai-notifications`: Agente programado en `n8n` y centro de notificaciones en `backend/` + `frontend/` para alertas de stock bajo, vencimientos CxC/CxP y escalamientos de WhatsApp.
- `whatsapp-human-handoff`: Monitor en tiempo real de conversaciones de WhatsApp en `frontend/` con estados (`BOT_ACTIVE`, `NEEDS_HUMAN`, `HUMAN_HANDLING`, `CLOSED`), toma de control humano, envío de respuestas vía Evolution API y devolución al bot.

### Modified Capabilities
- `whatsapp-agent`: Se amplía para registrar mensajes/estados en el backend, detectar intención de escalamiento humano (`NEEDS_HUMAN`) y omitir la respuesta automática cuando la conversación está en `HUMAN_HANDLING`.

## Impact

- **Backend (`backend/`):** Nueva migración `V9__init_ai_admin_and_notifications.sql`, módulos/controladores bajo `com.ferreteriavm.api.agent` y `com.ferreteriavm.api.aiadmin`, `SecurityConfig` (regla `ADMIN` para `/api/admin/ai/**`), propiedades `app.ai.*` en `application.yml`, y tests unitarios/integración.
- **n8n (`n8n-mcp`):** Nuevos workflows de Asistente Admin, Notificaciones y Envío Humano WhatsApp, más actualización del workflow `Agente WhatsApp Cotizaciones` (`kRz6mHtzTunOSLuN`).
- **Frontend (`frontend/`):** Nueva ruta en `src/routes/asistente.tsx`, ítem de navegación exclusivo `ADMIN` y badge de notificaciones en `AppShell.tsx`, más cliente API tipado.
- **Invariantes:** Ninguna operación de chat, monitor o notificación modifica `product_stock`, precios históricos ni documentos confirmados; `OPERATOR` no tiene acceso a `/api/admin/ai/**` ni a la vista `/asistente`.
