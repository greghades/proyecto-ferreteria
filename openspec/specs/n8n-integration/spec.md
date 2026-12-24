# n8n-integration Specification

## Purpose
Establecer el estándar obligatorio de integración, desarrollo, validación y prueba de flujos de trabajo de n8n mediante el servidor MCP `n8n-mcp` configurado en el entorno.

## Requirements

### Requirement: Uso obligatorio de n8n-mcp para desarrollo e integración de flujos
Todo desarrollo, modificación, validación, prueba o integración de flujos de trabajo (workflows) de n8n en el proyecto DEBE realizarse a través del servidor MCP `n8n-mcp` configurado en el entorno.

#### Scenario: Creación o actualización de un flujo de n8n
- **WHEN** se requiera crear o modificar un flujo de trabajo en n8n
- **THEN** el desarrollo DEBE ejecutarse utilizando las herramientas del servidor MCP `n8n-mcp` (por ejemplo, `n8n_create_workflow`, `n8n_update_full_workflow`, `n8n_update_partial_workflow`, `n8n_deploy_template`)
- **AND** NO se deben construir ni desplegar definiciones de flujos mediante edición manual de JSON o scripts HTTP ad-hoc fuera de `n8n-mcp`.

#### Scenario: Descubrimiento y validación de nodos y flujos
- **WHEN** se diseñe o modifique un flujo de n8n
- **THEN** se DEBEN consultar los nodos y recursos disponibles mediante `search_nodes`, `get_node` o `n8n_explore_node_resources`
- **AND** se DEBE validar el flujo mediante `validate_workflow` / `n8n_validate_workflow` antes de darlo por terminado.

#### Scenario: Pruebas y verificación de ejecución
- **WHEN** se necesite probar o verificar un flujo de n8n
- **THEN** se DEBEN utilizar las herramientas `n8n_test_workflow` y `n8n_executions` del servidor MCP `n8n-mcp`.
