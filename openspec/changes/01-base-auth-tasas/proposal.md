# Propuesta: 01-base-auth-tasas (Base Backend, Autenticación JWT, Auditoría y Tasa USD/VES)

## Por qué
El proyecto cuenta actualmente con un prototipo visual clonado de Lovable en `frontend/` (con datos simulados y selector de rol de prueba) y un directorio `backend/` vacío. Antes de construir catálogo, inventario, POS, CxC y compras, necesitamos establecer la base arquitectónica del backend en Java + Spring Boot + PostgreSQL + Flyway, garantizar autenticación real con JWT y control de acceso estricto por rol (`ADMIN` / `OPERATOR`), registrar auditoría base y habilitar la gestión de la tasa de cambio USD/VES (BCV con fallo silencioso offline + registro manual exclusivo de `ADMIN`), conectando estas capacidades e identidad visual de **Ferretería V&M** en `frontend/`.

## Qué cambia
1. **Estructura base de `backend/`:**
   - Proyecto Spring Boot (Java 21 + Maven) con arquitectura limpia por módulos, PostgreSQL, Flyway, Spring Security + JWT y manejo global de errores.
2. **Migración SQL inicial (`V1__init_base_auth_rates.sql`):**
   - Creación de tablas `roles`, `users`, `exchange_rates`, `payment_methods`, `audit_logs` y `system_settings` respetando `BIGSERIAL` y `NUMERIC(14,4)` (prohibido `FLOAT`/`DOUBLE`).
   - Seed inicial: roles `ADMIN` y `OPERATOR`, usuarios iniciales de prueba (con contraseñas cifradas con BCrypt), los 6 métodos de pago oficiales (`Zelle`, `Binance`, `Efectivo USD`, `Punto de Venta`, `Transferencia VES`, `Efectivo VES`) y una tasa inicial de referencia/configuración base.
3. **Autenticación JWT y RBAC:**
   - Endpoints `POST /api/auth/login` y `GET /api/auth/me`.
   - Control de acceso en backend por rol (`ADMIN` y `OPERATOR`), rechazando acciones privilegiadas con `403 Forbidden` y peticiones sin token válido con `401 Unauthorized`.
   - Servicio transversal de auditoría (`AuditService`) para registrar eventos en `audit_logs` (ej. actualización manual o sincronización de tasa de cambio).
4. **Gestión de Tasa de Cambio USD/VES:**
   - Consulta de tasa vigente (`GET /api/exchange-rates/current`) e historial reciente (`GET /api/exchange-rates/history`) para usuarios autenticados.
   - Registro manual de tasa (`POST /api/exchange-rates/manual`, exclusivo `ADMIN`) con precisión `NUMERIC(14,4)` y registro en `audit_logs`.
   - Consulta/sincronización BCV (`POST /api/exchange-rates/sync-bcv`, exclusivo `ADMIN`, más intento no bloqueante al arranque) con **fallo silencioso offline** que conserva la última tasa registrada sin bloquear la operación local.
5. **Identidad Visual y Conexión en `frontend/`:**
   - Aplicar identidad de **Ferretería V&M** ("Construimos tus sueños", paleta Naranja V&M / Gris Carbón en tokens `oklch` de `src/styles.css`, título y `logo-vm.png`).
   - Crear cliente HTTP centralizado `frontend/src/services/api.ts` con interceptor JWT y manejo de sesión `401`.
   - Implementar pantalla real de Login (`/login`) y protección de rutas autenticadas, eliminando el selector de rol de prueba de `AppShell.tsx` y mostrando usuario autenticado + rol + botón de cierre de sesión.
   - Conectar el indicador y modal de tasa de cambio en la barra superior a los endpoints reales de `exchange_rates` (lectura para todos; edición manual y botón de sincronización BCV exclusivos de `ADMIN`).

## Capacidades (Specs)
### Capacidades nuevas
- `auth-rbac`: Autenticación JWT, gestión de sesión (`/api/auth/login`, `/api/auth/me`), usuarios seed, control de acceso por rol (`ADMIN`/`OPERATOR`) y trazabilidad en `audit_logs`.
- `exchange-rates`: Consulta de tasa vigente/historial USD/VES, registro manual exclusivo `ADMIN` con `BigDecimal`/`NUMERIC(14,4)` y consulta BCV tolerante a modo offline.
- `ui-branding-session`: Identidad visual Ferretería V&M en `frontend/`, cliente API con JWT, pantalla de Login real, barra superior sin selector de rol de prueba e indicador/editor real de tasa USD/VES.

## Fuera de Alcance (en este slice)
- CRUD de usuarios desde la UI (los usuarios iniciales se cargan vía migración Flyway; gestión avanzada queda para iteración posterior si se requiere).
- Catálogo de productos, categorías, unidades, inventario, importación Excel, POS, clientes/CxC y compras/CxP (Slices 2 al 7).
- Cualquier funcionalidad listada en **Fuera de Alcance** de `docs/context/01-reglas-negocio.md` (gastos operativos, presupuestos, calibración por peso, respaldos VPS, impresoras ESC/POS, SENIAT).

## Impacto
- **Base de datos:** Nueva migración `V1__init_base_auth_rates.sql` en PostgreSQL local.
- **Backend:** Nuevo proyecto en `backend/` (Maven + Spring Boot).
- **Frontend:** Actualización de `frontend/src/styles.css`, `frontend/src/routes/__root.tsx`, `frontend/src/components/app/AppShell.tsx`, `frontend/src/lib/store.tsx`, nueva ruta `frontend/src/routes/login.tsx` y nuevo servicio `frontend/src/services/api.ts`.
- **Nota sobre asset:** `frontend/public/logo-vm.png` aún no existe en el repositorio; el diseño contemplará su referencia directa y respaldo visual hasta que el archivo PNG sea colocado en `frontend/public/logo-vm.png`.
