# Spec: whatsapp-human-handoff

## Purpose

Permitir al `ADMIN` monitorear en tiempo real las conversaciones de WhatsApp desde el ERP, tomar control humano para responder directamente al cliente y devolver la conversación al bot cuando finalice.

## ADDED Requirements

### Requirement: Monitor de conversaciones e historial WhatsApp
El backend y el frontend SHALL permitir al `ADMIN` listar conversaciones de WhatsApp filtrables por estado (`BOT_ACTIVE`, `NEEDS_HUMAN`, `HUMAN_HANDLING`, `CLOSED`) y visualizar su historial completo de mensajes en tiempo real.

#### Scenario: Visualización de conversaciones y mensajes
- **WHEN** el `ADMIN` abre la pestaña Monitor WhatsApp en `/asistente` y selecciona una conversación
- **THEN** el sistema muestra los mensajes ordenados cronológicamente diferenciando cliente (`USER`), bot (`ASSISTANT`) y administrador (`ADMIN`).

### Requirement: Toma de control y respuesta humana vía Evolution API
El backend SHALL permitir al `ADMIN` responder a una conversación de WhatsApp, despachando el mensaje a través de `n8n` hacia Evolution API y cambiando el estado de la conversación a `HUMAN_HANDLING`.

#### Scenario: Envío de respuesta humana al cliente
- **WHEN** el `ADMIN` envía un mensaje de respuesta desde el monitor de `/asistente`
- **THEN** el backend registra el mensaje con rol `ADMIN`, cambia el estado a `HUMAN_HANDLING` y solicita a `n8n` enviarlo por Evolution API al `remoteJid` del cliente.

### Requirement: Devolución al bot y cierre de conversación
El backend SHALL permitir al `ADMIN` devolver una conversación al bot (`BOT_ACTIVE`) o cerrarla (`CLOSED`), notificando o reflejando el estado para que el flujo automático actúe acorde.

#### Scenario: Devolver conversación al bot
- **WHEN** el `ADMIN` presiona "Devolver al bot" en una conversación en `HUMAN_HANDLING` o `NEEDS_HUMAN`
- **THEN** el estado pasa a `BOT_ACTIVE` y el agente IA vuelve a responder los siguientes mensajes del cliente.

#### Scenario: Cerrar conversación
- **WHEN** el `ADMIN` presiona "Cerrar conversación"
- **THEN** el estado pasa a `CLOSED`.
