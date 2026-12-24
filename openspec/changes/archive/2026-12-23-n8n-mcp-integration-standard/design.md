# Design: Estándar de Integración n8n vía MCP

## Enfoque
Este cambio es puramente normativo y de documentación técnica:
1. Se define la capacidad `n8n-integration` en OpenSpec con los escenarios `WHEN / THEN` que exigen el uso exclusivo de `n8n-mcp` para todo ciclo de vida de workflows n8n (descubrimiento de nodos, creación, actualización, validación y pruebas).
2. Al aplicar el cambio (`openspec-apply-change`), se documentará esta regla en `AGENTS.md` (sección de Invariantes / Estándares) y en `openspec/project.md` para que cualquier agente o desarrollador la aplique automáticamente.

## Herramientas `n8n-mcp` de referencia
- **Descubrimiento:** `search_nodes`, `get_node`, `n8n_explore_node_resources`, `search_templates`, `get_template`.
- **Ciclo de vida:** `n8n_create_workflow`, `n8n_get_workflow`, `n8n_list_workflows`, `n8n_update_full_workflow`, `n8n_update_partial_workflow`, `n8n_delete_workflow`, `n8n_deploy_template`.
- **Calidad y ejecución:** `validate_node`, `validate_workflow`, `n8n_validate_workflow`, `n8n_autofix_workflow`, `n8n_test_workflow`, `n8n_executions`.
