# Design: 15-rag-conocimiento-negocio-api-agente

## Arquitectura
1. **Backend (`backend/`):**
   - Filtro/interceptor o configuración de seguridad en Spring Security para `/api/agent/**` validando `X-Agent-Api-Key` contra `app.agent.api-key` (inyectada por env `AGENT_API_KEY`).
   - `AgentController` + `AgentService` de solo lectura que reutiliza los servicios existentes de catálogo, inventario y tasas, proyectando DTOs específicos (`AgentProductDto`, `AgentQuoteRequest`, `AgentQuoteResponse`) que omiten explícitamente costos y márgenes.
2. **Pipeline RAG (`n8n` + `pgvector`):**
   - Uso exclusivo de `n8n-mcp` (`search_nodes`, `get_node`, `n8n_create_workflow`, `n8n_validate_workflow`, `n8n_test_workflow`) para construir el workflow de ingesta de conocimiento del negocio hacia `pgvector` (768 dims).
