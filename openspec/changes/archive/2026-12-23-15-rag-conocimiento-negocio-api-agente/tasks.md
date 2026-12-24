# Tasks: 15-rag-conocimiento-negocio-api-agente

- [x] 1. Configurar propiedad `app.agent.api-key` (`AGENT_API_KEY`) y seguridad por cabecera `X-Agent-Api-Key` para `/api/agent/**` en `backend/`.
- [x] 2. Implementar DTOs seguros (`AgentProductDto`, `AgentQuoteRequest`, `AgentQuoteResponse`, `AgentRateDto`) sin campos de costo ni margen, y `AgentService` / `AgentController` de solo lectura (`/api/agent/products`, `/api/agent/rate`, `/api/agent/quote`).
- [x] 3. Agregar tests unitarios y de integración en `backend/` validando autenticación `X-Agent-Api-Key`, ausencia de costos en respuestas, cálculo exacto con `BigDecimal` y cero afectación de stock.
- [x] 4. Crear, validar y probar en `n8n` (exclusivamente vía `n8n-mcp`) el workflow de ingesta RAG del conocimiento del negocio hacia `pgvector` (768 dims).
- [x] 5. Verificar `mvn test` en `backend/` y comprobar el estado del workflow en `n8n` vía `n8n-mcp`.
