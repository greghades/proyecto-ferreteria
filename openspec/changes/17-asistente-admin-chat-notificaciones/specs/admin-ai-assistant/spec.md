# Spec: admin-ai-assistant

## Purpose

Permitir al usuario `ADMIN` consultar un chat asistente con IA integrado en el ERP para obtener respuestas operativas y resúmenes ejecutivos sin exponer credenciales de `n8n` al navegador.

## ADDED Requirements

### Requirement: Acceso exclusivo de ADMIN al chat asistente
El backend y el frontend SHALL restringir el acceso al chat asistente exclusivamente a usuarios autenticados con rol `ADMIN`.

#### Scenario: Rechazo a usuario OPERATOR en backend
- **WHEN** un usuario con rol `OPERATOR` envía una petición a `/api/admin/ai/chat`
- **THEN** el backend responde `403 Forbidden` sin invocar a `n8n`.

#### Scenario: Visibilidad en interfaz según rol
- **WHEN** un usuario inicia sesión en `frontend/`
- **THEN** la ruta `/asistente` y su enlace en el menú lateral son visibles y accesibles únicamente si el usuario tiene rol `ADMIN`.

### Requirement: BFF de chat asistente hacia n8n y Gemini
El backend SHALL actuar como intermediario seguro (BFF) recibiendo la consulta del `ADMIN` y reenviándola al webhook de `n8n` autenticado con secreto compartido, devolviendo la respuesta generada.

#### Scenario: Consulta exitosa del administrador
- **WHEN** el `ADMIN` envía un mensaje en el chat de `/asistente`
- **THEN** el backend reenvía la consulta y `sessionId` al webhook de `n8n` y retorna la respuesta del asistente al frontend.

#### Scenario: Servicio n8n no disponible
- **WHEN** `n8n` no responde o retorna error al procesar la consulta
- **THEN** el backend retorna un error controlado (`502` o `503`) con mensaje claro sin afectar el resto del ERP.

### Requirement: Resumen ejecutivo seguro para el asistente Admin
El backend SHALL exponer un endpoint interno autenticado por `X-Agent-Api-Key` para que `n8n` consulte métricas operativas agregadas de solo lectura (ventas del día, stock bajo, CxC/CxP pendientes y tasa BCV).

#### Scenario: Consulta de resumen por n8n
- **WHEN** `n8n` solicita `/api/agent/admin-summary` con `X-Agent-Api-Key` válida
- **THEN** el backend retorna totales agregados de solo lectura sin modificar inventario ni documentos.
