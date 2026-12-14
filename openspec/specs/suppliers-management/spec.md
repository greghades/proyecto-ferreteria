# suppliers-management Specification

## Purpose
Define la gestión de proveedores (CRUD y activación/desactivación) exclusivamente para el rol `ADMIN`, con auditoría en `audit_logs`.

## Requirements

### Requirement: Gestión de proveedores exclusiva para ADMIN
El sistema SHALL exponer `GET /api/suppliers` (con búsqueda `q` y filtro `includeInactive`), `POST /api/suppliers`, `PUT /api/suppliers/{id}` y `PATCH /api/suppliers/{id}/status` exclusivamente para el rol `ADMIN`, registrando cada creación, edición y cambio de estado en `audit_logs`.

#### Scenario: ADMIN crea y busca un proveedor
- **WHEN** un `ADMIN` envía `POST /api/suppliers` con `name = "Distribuidora Ferretera C.A."` y `documentId = "J-98765432-1"`
- **THEN** el sistema responde `201 Created` con el proveedor activo, registra la acción en `audit_logs` y lo retorna al consultar `GET /api/suppliers?q=Ferretera`

#### Scenario: OPERATOR no puede consultar ni crear proveedores
- **WHEN** un `OPERATOR` invoca `GET /api/suppliers` o `POST /api/suppliers`
- **THEN** el sistema responde `403 Forbidden`
