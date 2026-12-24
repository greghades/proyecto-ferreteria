# Spec: ai-agent-api

## ADDED Requirements

### Requirement: Autenticación dedicada para el agente n8n
Los endpoints expuestos para el agente de IA (`n8n`) DEBEN requerir una clave de servicio dedicada (`X-Agent-Api-Key`) configurada por variable de entorno y no deben permitir acceso anónimo.

#### Scenario: Petición sin API Key o con API Key inválida
- **WHEN** un cliente llama a un endpoint `/api/agent/**` sin la cabecera `X-Agent-Api-Key` o con un valor incorrecto
- **THEN** el backend DEBE responder con HTTP `401 Unauthorized` o `403 Forbidden`
- **AND** no debe devolver datos del catálogo ni de tasas.

### Requirement: Consulta segura de catálogo y cotización sin exponer costos
Los endpoints del agente DEBEN devolver únicamente información comercial pública (código, nombre, categoría, unidad, stock disponible, precio USD, precio VES, `offer_price_usd`) y cálculos de cotización con `BigDecimal`, sin exponer jamás `cost_usd`, márgenes ni información interna de proveedores o CxC/CxP.

#### Scenario: Búsqueda de productos para el agente
- **WHEN** `n8n` consulta `/api/agent/products` con una `X-Agent-Api-Key` válida
- **THEN** el backend responde con los productos activos y su stock/precios actuales
- **AND** la respuesta JSON NO contiene campos de costo (`costUsd`, `cost_usd`) ni margen.

#### Scenario: Cálculo de cotización de solo lectura
- **WHEN** `n8n` envía una lista de ítems (producto, unidad, cantidad) a `/api/agent/quote`
- **THEN** el backend calcula los subtotales y totales en USD, VES (tasa BCV vigente) y total en oferta divisas (100% USD si aplica) usando `BigDecimal`
- **AND** NO modifica `product_stock` ni registra movimientos en `inventory_movements`.

### Requirement: Pipeline RAG del negocio en pgvector vía n8n-mcp
El flujo de ingesta e indexación de conocimiento del negocio hacia `pgvector` DEBE desarrollarse, validarse y probarse exclusivamente mediante las herramientas del servidor MCP `n8n-mcp`.

#### Scenario: Indexación de conocimiento del negocio en pgvector
- **WHEN** se ejecute el workflow de ingesta RAG en `n8n`
- **THEN** los documentos de conocimiento del negocio se fragmentan, se generan embeddings de 768 dimensiones y se almacenan en la tabla vectorial de `pgvector`
- **AND** el workflow ha sido creado y validado con `n8n-mcp` (`validate_workflow` / `n8n_validate_workflow`).
