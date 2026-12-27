# Spec Delta

## Purpose

Define el comportamiento opt-in del Modo Demo (`APP_DEMO_MODE=true`) para precargar de forma idempotente datos realistas de negocio y exponer accesos rápidos de prueba en la pantalla de Login dirigidos a reclutadores, garantizando aislamiento total respecto a despliegues locales o productivos.

## ADDED Requirements

### Requirement: Activación estrictamente opt-in del Modo Demo
El sistema SHALL mantener el Modo Demo desactivado por defecto (`app.demo.enabled=false`, controlado vía variable de entorno `APP_DEMO_MODE`). Cuando esté desactivado, el sistema NO sembrará datos demo adicionales ni expondrá credenciales en ningún endpoint ni en la interfaz de usuario.

#### Scenario: Comportamiento por defecto en entorno local o productivo
- **WHEN** la aplicación arranca sin `APP_DEMO_MODE=true` y se consulta `GET /api/auth/demo-config`
- **THEN** el backend responde `200 OK` con `{ "demoMode": false, "accounts": [] }`, no ejecuta el sembrador de datos demo y la pantalla `/login` se renderiza sin botones ni tarjetas de credenciales demo

### Requirement: Sembrado idempotente de datos realistas de ferretería respetando invariantes de dominio
Cuando `app.demo.enabled=true`, el backend SHALL ejecutar al arranque (tras Flyway) un sembrador transaccional e idempotente que, solo si el catálogo está vacío, cree productos realistas con `BigDecimal`, existencias vía `inventory_movements` (incluyendo alertas de stock bajo y cero stock negativo), clientes, proveedores, ventas de contado/crédito, compras confirmadas, conversaciones de WhatsApp y notificaciones admin.

#### Scenario: Primer arranque en ambiente demo con base recién migrada
- **WHEN** la aplicación arranca con `APP_DEMO_MODE=true` sobre una base de datos vacía tras Flyway (`V1`–`V9`)
- **THEN** el sembrador crea los registros demo completos en una transacción consistente, cada producto con stock posee su registro correspondiente en `inventory_movements` (`quantity_base >= 0`), y las vistas de Dashboard, Catálogo, Inventario, POS, Cuentas por Cobrar, Compras/CxP y Monitor WhatsApp muestran información operativa realista

#### Scenario: Reinicio posterior en ambiente demo con datos ya existentes
- **WHEN** la aplicación se reinicia con `APP_DEMO_MODE=true` sobre una base de datos que ya contiene productos
- **THEN** el sembrador detecta que el catálogo no está vacío, omite toda inserción y no duplica productos, movimientos, clientes, proveedores, ventas, compras ni conversaciones

### Requirement: Acceso rápido con credenciales demo en la pantalla de Login
Cuando `app.demo.enabled=true`, el endpoint público `GET /api/auth/demo-config` SHALL devolver `{ "demoMode": true, "accounts": [...] }` con las cuentas de prueba (`ADMIN` y `OPERATOR`), y la pantalla `/login` SHALL mostrar una tarjeta de "Modo Demo" con accesos rápidos de un clic que autentiquen al usuario mediante el flujo real de `POST /api/auth/login` con JWT.

#### Scenario: Reclutador inicia sesión en 1 clic como Administrador u Operador
- **WHEN** un visitante abre `/login` en un entorno con `APP_DEMO_MODE=true` y pulsa el botón de acceso rápido de Administrador (u Operador)
- **THEN** el frontend invoca `POST /api/auth/login` con las credenciales reales de la cuenta seleccionada, recibe un token JWT válido del backend y redirige a `/` (para `ADMIN`) o `/catalogo` (para `OPERATOR`) respetando intactas todas las reglas RBAC del backend
