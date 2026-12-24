# AGENTS.md — Contrato de Desarrollo (OpenSpec + Antigravity)

## 1. Fuente de Verdad
Lee siempre `openspec/project.md`, `openspec/specs/` y `docs/mvp-backlog.md` antes de iniciar cualquier tarea. Las reglas detalladas viven en `docs/context/`.

## 2. Flujo Obligatorio por Cambio (OpenSpec)
Todo desarrollo se ejecuta estrictamente **un Vertical Slice a la vez** siguiendo el ciclo:
1. **Descubrimiento (solo para features nuevas fuera del backlog actual):** Ejecutar la skill `mvp-discovery-openspec` para entrevistar al usuario y añadir el nuevo slice a `docs/mvp-backlog.md`.
2. **`propose`:** Crear `openspec/changes/<change-id>/` con propuesta, deltas (`WHEN / THEN`) y `tasks.md`. **Detenerse y esperar aprobación del usuario antes de programar.**
3. **`apply`:** Implementar `tasks.md` en orden estricto: Migración Flyway → Backend + Tests → Conexión Frontend (`frontend/`).
4. **`archive`:** Solo tras pasar pruebas y build, archivar el cambio en `openspec/changes/archive/` y actualizar `openspec/specs/` + marcar el slice como `Completado` en `docs/mvp-backlog.md`.

## 3. Regla de Commits Automáticos (Conventional Commits)
- Al completar y verificar cada bloque lógico de `tasks.md` (o al cerrar el slice tras pasar tests), ejecuta automáticamente `git add` y `git commit` usando el `change-id` como scope:
  - Formato: `<tipo>(<change-id>): <descripción corta en español>`
  - Tipos permitidos: `feat`, `fix`, `refactor`, `test`, `docs`, `chore`.
  - Ejemplo: `feat(01-base-auth-tasas): agregar migracion inicial y login JWT`
- **Bloqueo de seguridad:** NUNCA hagas commit si fallan los tests del backend (`mvn test` / `./gradlew test`) o el build del frontend (`npm run build`).
- **Nunca hagas `git push` automático** sin confirmación explícita del usuario.

## 4. Invariantes Críticas
- Prohibido `float`/`double` para dinero o cantidades.
- Cero stock negativo (`quantity_base >= 0`) y trazabilidad obligatoria vía `inventory_movements`.
- Pagos mixtos permitidos en ventas de contado (`CASH`); moneda única estricta en Cuentas por Cobrar (`CREDIT`).
- Respetar estrictamente la lista de **Fuera de Alcance** en `docs/context/01-reglas-negocio.md`.
- **Integración n8n:** Cualquier integración o desarrollo, modificación, validación o prueba de un flujo de n8n DEBE realizarse exclusivamente a través del servidor MCP `n8n-mcp` configurado (`search_nodes`, `get_node`, `validate_workflow`, `n8n_create_workflow`, `n8n_update_partial_workflow`, `n8n_test_workflow`, etc.).