# customers-management Specification

## Purpose
Define la gestión de clientes en mostrador para `ADMIN` y `OPERATOR` (`GET /api/customers`, `POST /api/customers`, `PUT /api/customers/{id}`, `PATCH /api/customers/{id}/status`), con auditoría en `audit_logs`.

## Requirements

### Requirement: Gestión de clientes en mostrador (ADMIN y OPERATOR)
El sistema SHALL exponer `GET /api/customers` (búsqueda por nombre, documento o teléfono mediante `q`), `POST /api/customers` y `PUT /api/customers/{id}` para usuarios autenticados (`ADMIN` y `OPERATOR`), permitiendo crear y actualizar clientes con `name` obligatorio y campos opcionales (`documentId`, `phone`, `email`, `address`, `notes`), registrando cada alta/edición en `audit_logs`.

#### Scenario: Operador crea un cliente nuevo y lo consulta en el buscador
- **WHEN** un `OPERATOR` envía `POST /api/customers` con `name = "Constructora Los Andes C.A."` y `phone = "0414-1234567"`
- **THEN** el sistema responde `201 Created` con el cliente activo (`active = true`), registra la operación en `audit_logs` y lo devuelve al buscar `GET /api/customers?q=Andes`

#### Scenario: Rechazo de cliente sin nombre
- **WHEN** un usuario envía `POST /api/customers` con `name` vacío o en blanco
- **THEN** el sistema responde `400 Bad Request` indicando que el nombre del cliente es obligatorio
