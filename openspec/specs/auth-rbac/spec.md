# auth-rbac Specification

## Purpose
Define los requisitos de autenticación mediante JWT, control de acceso estricto por rol (`ADMIN` y `OPERATOR`) en backend, esquema inicial en PostgreSQL vía Flyway y registro de auditoría base para Ferretería V&M.

## Requirements

### Requirement: Autenticación con JWT
El sistema SHALL autenticar usuarios activos mediante usuario y contraseña contra la tabla `users` (hash BCrypt) y emitir un token JWT firmado con el rol del usuario (`ADMIN` o `OPERATOR`).

#### Scenario: Inicio de sesión exitoso como ADMIN u OPERATOR
- **WHEN** un cliente envía `POST /api/auth/login` con `username` y `password` válidos de un usuario con `is_active = true`
- **THEN** el backend responde `200 OK` con `accessToken`, `tokenType: "Bearer"`, `expiresInSeconds` y el objeto `user` (`id`, `username`, `fullName`, `role`) sin exponer `password_hash`

#### Scenario: Credenciales inválidas o usuario inactivo
- **WHEN** un cliente envía `POST /api/auth/login` con contraseña incorrecta, usuario inexistente o usuario con `is_active = false`
- **THEN** el backend responde `401 Unauthorized` con un mensaje de error genérico sin revelar si el usuario existe

#### Scenario: Consulta de sesión actual
- **WHEN** un cliente envía `GET /api/auth/me` con un JWT válido en el header `Authorization: Bearer <token>`
- **THEN** el backend responde `200 OK` con `id`, `username`, `fullName` y `role` del usuario autenticado

#### Scenario: Petición sin token o con token expirado/inválido
- **WHEN** un cliente accede a cualquier endpoint protegido sin token Bearer o con un token inválido/expirado
- **THEN** el backend responde `401 Unauthorized`

### Requirement: Control de acceso por rol en backend (RBAC)
El sistema SHALL validar los permisos por rol (`ADMIN` vs. `OPERATOR`) en cada endpoint del backend, prohibiendo que un `OPERATOR` ejecute acciones exclusivas de `ADMIN`.

#### Scenario: Operador intenta ejecutar una acción exclusiva de ADMIN
- **WHEN** un usuario autenticado con rol `OPERATOR` envía una petición a un endpoint exclusivo de `ADMIN` (como `POST /api/exchange-rates/manual` o `POST /api/exchange-rates/sync-bcv`)
- **THEN** el backend rechaza la operación con `403 Forbidden` y no modifica el estado de la base de datos

#### Scenario: Administrador ejecuta una acción privilegiada
- **WHEN** un usuario autenticado con rol `ADMIN` envía una petición válida a un endpoint exclusivo de `ADMIN`
- **THEN** el backend autoriza y procesa la operación normalmente

### Requirement: Esquema inicial y datos semilla (Flyway)
El sistema SHALL inicializar mediante migración Flyway `V1__init_base_auth_rates.sql` las tablas `roles`, `users`, `exchange_rates`, `payment_methods`, `audit_logs` y `system_settings`, incluyendo los datos semilla requeridos por el dominio.

#### Scenario: Aplicación de migración inicial limpia
- **WHEN** el backend inicia contra una base de datos PostgreSQL vacía
- **THEN** Flyway aplica `V1__init_base_auth_rates.sql` creando las 6 tablas con claves primarias `BIGSERIAL`, tipos `NUMERIC(14,4)` para tasas, los roles `ADMIN` y `OPERATOR`, usuarios iniciales de prueba activos, y exactamente los 6 métodos de pago semilla (`Zelle`, `Binance`, `Efectivo USD`, `Punto de Venta`, `Transferencia VES`, `Efectivo VES`) con sus monedas correspondientes (`USD` / `VES`)

### Requirement: Registro de auditoría base
El sistema SHALL registrar en `audit_logs` quién y cuándo ejecuta operaciones auditables del slice (como cambios manuales o sincronización de tasa de cambio), guardando valores anteriores y nuevos.

#### Scenario: Auditoría al actualizar tasa de cambio
- **WHEN** un `ADMIN` registra una nueva tasa de cambio
- **THEN** el sistema persiste un registro en `audit_logs` con `user_id`, `entity_type = "EXCHANGE_RATE"`, `entity_id`, `action`, `old_values`, `new_values` y `created_at`
