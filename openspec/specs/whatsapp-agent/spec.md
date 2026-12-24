# whatsapp-agent Specification

## Purpose

Definir la integración del Agente de WhatsApp mediante Evolution API (Docker + QR), n8n y Google Gemini (`gemini-2.5-flash` + `pgvector`) para atención automática y cotizaciones en vivo sin exponer costos ni modificar stock.

## Requirements

### Requirement: Servicio Evolution API en Docker para WhatsApp (QR)
El stack Docker IA (`docker-compose.ai.yml`) SHALL incluir un servicio `evolution-api` aislado en `ferreteria-ai-net` con persistencia de sesión/instancia, autenticación por API Key (`EVOLUTION_API_KEY`) y configuración de variables en `.env.ai.example` para vincular una cuenta de WhatsApp mediante código QR y emitir webhooks hacia `n8n`.

#### Scenario: Arranque de Evolution API junto al stack IA
- **WHEN** se levanta `docker compose -f docker-compose.ai.yml --env-file .env.ai up -d`
- **THEN** el servicio `evolution-api` inicia saludable en su puerto configurado (ej. `127.0.0.1:8081:8080`) dentro de `ferreteria-ai-net`
- **AND** puede alcanzar a `http://n8n:5678/webhook/...` por red interna Docker sin depender de la exposición pública para el tráfico entre contenedores.

### Requirement: Recepción y filtrado de mensajes de WhatsApp en n8n
El workflow de agente WhatsApp en `n8n` (desarrollado y validado exclusivamente vía `n8n-mcp`) SHALL recibir eventos `messages.upsert` desde Evolution API y procesar únicamente mensajes entrantes de texto provenientes de clientes individuales.

#### Scenario: Ignorar mensajes propios o eventos irrelevantes
- **WHEN** Evolution API envía un webhook con `fromMe: true`, un evento distinto a `messages.upsert`, o un mensaje de grupo/vacío
- **THEN** el flujo detiene el procesamiento antes de invocar al agente IA y evita bucles de auto-respuesta.

#### Scenario: Procesar mensaje entrante de cliente
- **WHEN** un cliente envía un mensaje de texto por WhatsApp (`fromMe: false`)
- **THEN** el flujo extrae `remoteJid` (número/chat), el texto del mensaje y la instancia de Evolution API, y los pasa al Agente IA.

### Requirement: Agente IA Gemini con RAG y cotizaciones en vivo sin exponer costos
El Agente IA en `n8n` SHALL usar Google Gemini (`gemini-2.5-flash`) conectado a la herramienta RAG (`pgvector` sobre `business_knowledge`) y a herramientas HTTP autenticadas (`X-Agent-Api-Key`) contra `/api/agent/products`, `/api/agent/rate` y `/api/agent/quote` del backend Spring Boot.

#### Scenario: Consulta de conocimiento del negocio (horarios, pagos, políticas)
- **WHEN** el cliente pregunta por horarios de atención, métodos de pago o políticas de despacho
- **THEN** el agente consulta el vector store `business_knowledge` en `pgvector` y responde con la información oficial del negocio.

#### Scenario: Cotización en vivo en USD, VES y oferta divisas (100% USD)
- **WHEN** el cliente solicita precios o una cotización de uno o más productos
- **THEN** el agente consulta `/api/agent/products`, `/api/agent/rate` y/o `/api/agent/quote` con `X-Agent-Api-Key`
- **AND** presenta al cliente los montos en USD, su equivalente en Bolívares a tasa BCV vigente y el precio/total de oferta en divisas (100% USD) si aplica
- **AND** NUNCA expone costos (`cost_usd`), márgenes ni descuenta stock del inventario.

### Requirement: Respuesta automática al cliente vía Evolution API
El workflow SHALL enviar la respuesta generada por el Agente IA al `remoteJid` del cliente mediante el endpoint de envío de texto de Evolution API autenticado con `EVOLUTION_API_KEY`.

#### Scenario: Entrega de respuesta al chat de WhatsApp
- **WHEN** el Agente IA produce una respuesta para el cliente
- **THEN** `n8n` realiza una petición `POST` a Evolution API (`/message/sendText/{instance}`) con `number` y `text`, cerrando el ciclo de atención.
