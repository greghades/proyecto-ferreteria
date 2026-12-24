# Spec: ai-notifications

## Purpose

Proveer un centro de notificaciones administrativas en el ERP alimentado por un agente programado en `n8n` y por eventos de escalamiento humano desde WhatsApp.

## ADDED Requirements

### Requirement: Persistencia y consulta de notificaciones administrativas
El backend SHALL persistir notificaciones administrativas con tipo, título, mensaje, severidad, estado de lectura y marca de tiempo, exponiéndolas únicamente para rol `ADMIN`.

#### Scenario: Listado de notificaciones y conteo de no leídas
- **WHEN** el `ADMIN` consulta `/api/admin/ai/notifications`
- **THEN** el backend retorna las notificaciones ordenadas de más reciente a más antigua junto con el conteo de no leídas.

#### Scenario: Marcar notificaciones como leídas
- **WHEN** el `ADMIN` marca una notificación o todas como leídas
- **THEN** el backend actualiza su estado de lectura y el contador en la cabecera del ERP se actualiza.

### Requirement: Publicación de alertas desde n8n
El backend SHALL permitir que `n8n` publique alertas proactivas en `/api/agent/notifications` autenticadas mediante `X-Agent-Api-Key`, evitando duplicados activos equivalentes.

#### Scenario: Publicación de alerta de stock bajo o vencimiento
- **WHEN** el workflow de notificaciones en `n8n` detecta productos bajo mínimo o documentos CxC/CxP próximos a vencer y envía `POST /api/agent/notifications`
- **THEN** el backend registra la notificación para el `ADMIN` si no existe una alerta activa equivalente sin leer.

#### Scenario: Rechazo sin API Key válida
- **WHEN** se intenta publicar en `/api/agent/notifications` sin `X-Agent-Api-Key` válida
- **THEN** el backend rechaza la petición con `401 Unauthorized`.
