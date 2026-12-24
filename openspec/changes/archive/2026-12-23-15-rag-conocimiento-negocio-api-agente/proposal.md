# Proposal: 15-rag-conocimiento-negocio-api-agente

## Qué y Por Qué
Para que el ecosistema de Asistente IA (`n8n` + `pgvector` + Gemini) pueda responder consultas del negocio y generar cotizaciones precisas sin comprometer la seguridad ni las invariantes del ERP, se requiere:
1. **Endpoints seguros de solo lectura y cotización en Spring Boot** dedicados al agente (`n8n`), autenticados por API Key dedicada (o token de servicio) y aislados de las rutas de administración, garantizando que **nunca se expongan costos (`cost_usd`), márgenes ni datos sensibles** y respetando el RBAC del sistema.
2. **Pipeline RAG del negocio en `pgvector`**, construido mediante flujos de `n8n` (usando exclusivamente el servidor MCP `n8n-mcp`), que indexe el conocimiento del negocio (políticas, horarios, catálogo público/descripciones) con embeddings de Gemini (`text-embedding-004`, 768 dimensiones) en la base vectorial ya provisionada en el slice 14.

## Alcance
- **Incluido:**
  - Endpoints REST en `backend/` de solo lectura para consulta de catálogo público (precios USD/VES, `offer_price_usd`, stock disponible, unidades), tasa BCV vigente y simulación/cálculo de cotización sin afectar inventario ni caja.
  - Seguridad por cabecera `X-Agent-Api-Key` (configurable por variable de entorno) para el consumo desde `n8n`.
  - Tests unitarios y de integración en `backend/` verificando que no se exponen costos y que se rechazan peticiones sin API Key válida.
  - Documentación/base de conocimiento del negocio y workflow de ingesta RAG en `n8n` → `pgvector` creado, validado y probado exclusivamente vía `n8n-mcp`.
- **Excluido:**
  - Integración con Evolution API / WhatsApp (corresponde al slice `16-agente-whatsapp-cotizaciones-n8n`).
  - Chat de administrador en `frontend/` y monitor en tiempo real (corresponde al slice `17-asistente-admin-chat-notificaciones`).
