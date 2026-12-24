# Spec Delta: whatsapp-agent

## ADDED Requirements

### Requirement: Trazabilidad de conversación y control de escalamiento humano en n8n
El workflow de agente WhatsApp en `n8n` SHALL registrar cada mensaje entrante y saliente en el backend (`/api/agent/whatsapp/messages`), consultar el estado actual de la conversación y omitir la respuesta automática del bot cuando la conversación esté en estado `HUMAN_HANDLING`.

#### Scenario: Registro de mensaje entrante y verificación de estado
- **WHEN** llega un mensaje válido de un cliente (`fromMe: false`) al webhook de WhatsApp en `n8n`
- **THEN** `n8n` registra el mensaje en `/api/agent/whatsapp/messages` y recibe el estado actual de la conversación.

#### Scenario: Pausa automática durante atención humana
- **WHEN** el estado retornado para la conversación es `HUMAN_HANDLING`
- **THEN** `n8n` no invoca al Agente IA ni envía respuesta automática por Evolution API.

#### Scenario: Escalamiento a humano por solicitud del cliente
- **WHEN** el cliente solicita hablar con una persona/asesor o el agente determina que requiere atención humana
- **THEN** la conversación pasa a estado `NEEDS_HUMAN` y se genera una notificación administrativa para el `ADMIN`.
