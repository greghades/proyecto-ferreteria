# Proposal: Estándar de Integración y Desarrollo de Flujos n8n vía MCP

## Qué y Por Qué
Actualmente el proyecto cuenta con el servidor MCP `n8n-mcp` configurado en el entorno de desarrollo, pero no existe una especificación formal que exija su uso para la creación, modificación, validación o prueba de flujos de trabajo en n8n.

Establecer como estándar obligatorio que **cualquier integración o desarrollo de un flujo de n8n se realice a través del servidor MCP `n8n-mcp` configurado** garantiza:
- Consistencia en la definición y validación de nodos y workflows.
- Uso de herramientas especializadas (`search_nodes`, `get_node`, `validate_workflow`, `n8n_create_workflow`, `n8n_update_partial_workflow`, `n8n_test_workflow`, etc.) en lugar de edición manual propensa a errores o llamadas HTTP ad-hoc.
- Trazabilidad y verificación automatizada antes de desplegar o activar flujos.

## Alcance
- **Incluido:**
  - Especificación formal en `openspec/specs/n8n-integration/spec.md`.
  - Actualización de la documentación de contrato/proyecto (`AGENTS.md` y/o `openspec/project.md`) para reflejar la regla obligatoria de uso de `n8n-mcp`.
- **Excluido:**
  - Implementación de flujos de n8n específicos (cada flujo futuro tendrá su propio cambio/slice si aplica).
  - Modificación de la configuración del servidor MCP `n8n-mcp`.
