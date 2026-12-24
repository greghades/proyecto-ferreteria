# Tasks: 17-asistente-admin-chat-notificaciones

## 1. Migración Flyway (Base de Datos)

- [x] 1.1 Crear `backend/src/main/resources/db/migration/V9__init_ai_admin_and_notifications.sql` con las tablas `whatsapp_conversations` (estado `BOT_ACTIVE`/`NEEDS_HUMAN`/`HUMAN_HANDLING`/`CLOSED`), `whatsapp_messages` (`USER`/`ASSISTANT`/`ADMIN`/`SYSTEM`) y `admin_notifications` (con `dedupe_key`, severidad y `is_read`), verificando que Hibernate `ddl-auto: validate` y `mvn test` arranquen sin errores de esquema.

## 2. Backend Spring Boot + Tests

- [x] 2.1 Configurar propiedades `app.ai.n8n-base-url`, `app.ai.webhook-secret` y timeouts en `application.yml` / `application-test.yml`, y actualizar `SecurityConfig` para proteger `/api/admin/ai/**` con rol `ADMIN` (`403` para `OPERATOR`).
- [x] 2.2 Ampliar `/api/agent/**` (`AgentController` / `AgentService` autenticado por `X-Agent-Api-Key`) con `GET /api/agent/admin-summary` (solo lectura: ventas del día, stock bajo, CxC/CxP pendientes, tasa BCV), `POST /api/agent/whatsapp/messages` (registro de turno + retorno de estado actual + escalamiento `NEEDS_HUMAN`) y `POST /api/agent/notifications` (con deduplicación por `dedupeKey`), junto con tests unitarios/integración verificando autenticación y no exposición de costos.
- [x] 2.3 Implementar módulo `com.ferreteriavm.api.aiadmin` (`AiAdminController`, `AiAdminService`, entidades/repositorios JPA y cliente `RestClient` hacia `n8n`) para: chat BFF (`POST /api/admin/ai/chat`), monitor WhatsApp (`GET /api/admin/ai/conversations`, `GET /api/admin/ai/conversations/{id}/messages`, `POST /api/admin/ai/conversations/{id}/reply`, `POST /api/admin/ai/conversations/{id}/release`, `POST /api/admin/ai/conversations/{id}/close`) y centro de notificaciones (`GET /api/admin/ai/notifications`, `POST /api/admin/ai/notifications/{id}/read`, `POST /api/admin/ai/notifications/read-all`), cubriendo RBAC (`ADMIN` vs `OPERATOR`), transiciones de estado y manejo de `n8n` no disponible con `mvn test`.

## 3. Workflows n8n (exclusivamente vía `n8n-mcp`)

- [x] 3.1 Crear, validar y probar vía `n8n-mcp` el workflow **Asistente Admin Chat** (`POST /webhook/admin-assistant` con validación de secreto, AI Agent `gemini-2.5-flash`, memoria Postgres, herramienta RAG `business_knowledge` y herramientas HTTP `/api/agent/products`, `/api/agent/rate`, `/api/agent/admin-summary`).
- [x] 3.2 Crear, validar y probar vía `n8n-mcp` el workflow **Agente Notificaciones Admin** (Schedule Trigger periódico que consulta `/api/agent/admin-summary` y publica alertas de stock bajo y vencimientos CxC/CxP en `/api/agent/notifications`).
- [x] 3.3 Crear y validar vía `n8n-mcp` el workflow **Envio Humano WhatsApp** (`POST /webhook/whatsapp-human-reply` → `POST http://evolution-api:8080/message/sendText/{instance}`) y actualizar el workflow **Agente WhatsApp Cotizaciones** (`kRz6mHtzTunOSLuN`) para registrar mensajes en `/api/agent/whatsapp/messages`, omitir respuesta automática en `HUMAN_HANDLING` y activar `NEEDS_HUMAN` cuando corresponda.

## 4. Conexión Frontend (`frontend/`) y Verificación Integral

- [x] 4.1 Agregar cliente API tipado en `frontend/src/services/` para `/api/admin/ai/**` y actualizar `AppShell.tsx` con el enlace "Asistente IA" (`/asistente`) exclusivo para `ADMIN` y el indicador de notificaciones no leídas en cabecera.
- [x] 4.2 Implementar la vista `frontend/src/routes/asistente.tsx` (protegida con `AdminOnly`) con las pestañas **Chat Asistente**, **Monitor WhatsApp** (filtros por estado, historial en vivo con polling, caja de respuesta humana y botones *Tomar control* / *Devolver al bot* / *Cerrar*) y **Notificaciones** (marcar leída / todas leídas).
- [x] 4.3 Verificar `mvn test` en `backend/` y `npm run build` en `frontend/` pasando al 100%.
