# Tareas de Implementación: 01-base-auth-tasas

> Orden obligatorio según `AGENTS.md`: **Migración Flyway → Backend + Tests → Conexión Frontend (`frontend/`)**.

## 1. Estructura Backend y Migración Flyway
- [x] 1.1 Inicializar proyecto Maven + Spring Boot 3.4.x (Java 21) en `backend/` (`pom.xml`, clase principal `FerreteriaVmApplication`, `application.yml`, `application-test.yml`).
- [x] 1.2 Crear migración `backend/src/main/resources/db/migration/V1__init_base_auth_rates.sql` con las tablas `roles`, `users`, `exchange_rates`, `payment_methods`, `audit_logs` y `system_settings` usando `BIGSERIAL` y `NUMERIC(14,4)`.
- [x] 1.3 Incluir en `V1__init_base_auth_rates.sql` los datos semilla: roles `ADMIN`/`OPERATOR`, usuarios iniciales de prueba (`admin` y `operador` con hashes BCrypt), los 6 métodos de pago (`Zelle`, `Binance`, `Efectivo USD`, `Punto de Venta`, `Transferencia VES`, `Efectivo VES`), tasa inicial base y parámetros básicos en `system_settings`.

## 2. Backend: Seguridad JWT, Auditoría y Tasa de Cambio
- [x] 2.1 Implementar entidades JPA y repositorios para `Role`, `User`, `ExchangeRate`, `PaymentMethod`, `AuditLog` y `SystemSetting` (usando `BigDecimal` para `rateVesPerUsd`).
- [x] 2.2 Implementar `AuditService` para persistir registros en `audit_logs` con usuario, entidad, acción, valores previos/nuevos y motivo.
- [x] 2.3 Implementar seguridad stateless con Spring Security + `JwtService` + `JwtAuthenticationFilter` + `CustomUserDetailsService` + `CorsConfig` + `GlobalExceptionHandler`.
- [x] 2.4 Implementar `AuthService` y `AuthController` (`POST /api/auth/login`, `GET /api/auth/me`) y endpoint público `GET /api/health`.
- [x] 2.5 Implementar `BcvRateClient` (con timeout corto y fallo silencioso offline), `BcvStartupSyncListener` (`ApplicationReadyEvent` controlado por `app.bcv.sync-on-startup` con `try/catch` silencioso), `ExchangeRateService` y `ExchangeRateController` (`GET /api/exchange-rates/current`, `GET /api/exchange-rates/history`, `POST /api/exchange-rates/manual` exclusivo `ADMIN`, `POST /api/exchange-rates/sync-bcv` exclusivo `ADMIN`).
- [x] 2.6 Escribir tests unitarios y de integración en `backend/src/test/`:
  - Login exitoso (`ADMIN` y `OPERATOR`), credenciales inválidas y usuario inactivo (`401`).
  - Acceso a `/api/auth/me` con y sin JWT.
  - Control de acceso RBAC: `OPERATOR` bloqueado con `403` al intentar registrar tasa manual o sincronizar BCV.
  - Registro manual de tasa por `ADMIN` (validación `BigDecimal` > 0, inmutabilidad de histórico y registro en `audit_logs`).
  - Sincronización BCV online exitosa y fallo silencioso offline (`synced: false`, conserva tasa vigente).
  - Arranque con `BcvStartupSyncListener` cuando `BcvRateClient` falla (offline/excepción), verificando que no propaga excepción y que `GET /api/exchange-rates/current` sigue devolviendo la última tasa guardada.
  - Verificación de migración Flyway y presencia de los 6 métodos de pago semilla.
- [x] 2.7 Ejecutar `mvn test` en `backend/` y verificar que todas las pruebas pasen en verde.

## 3. Frontend: Identidad Ferretería V&M, Login Real y Tasa USD/VES
- [ ] 3.1 Actualizar tokens de diseño `oklch` en `frontend/src/styles.css` con la paleta **Ferretería V&M** (Naranja V&M `#EA580C`/`#F26B00`, Gris Carbón `#27272A`/`#3F3F46`, fondos `#F4F4F5`/`#FFFFFF`, semánticos verde/ámbar/rojo).
- [ ] 3.2 Actualizar marca en `frontend/src/routes/__root.tsx` y `frontend/src/components/app/AppShell.tsx` a **Ferretería V&M** (*"Construimos tus sueños"*, título `Ferretería V&M — Gestión y POS`, referencia a `/logo-vm.png` con respaldo visual si el archivo aún no existe).
- [ ] 3.3 Crear cliente HTTP centralizado `frontend/src/services/api.ts` con soporte JWT (seguro en SSR), manejo de errores tipado y limpieza automática de sesión ante `401`.
- [ ] 3.4 Crear contexto de autenticación `frontend/src/lib/auth.tsx` (login, logout, hidratación con `/api/auth/me`) y sincronizar el rol/usuario real con `frontend/src/lib/store.tsx`.
- [ ] 3.5 Crear pantalla de Login `frontend/src/routes/login.tsx` con identidad Ferretería V&M y proteger las rutas privadas para redirigir a `/login` si no hay sesión activa.
- [ ] 3.6 Actualizar `frontend/src/components/app/AppShell.tsx`:
  - Eliminar el selector de rol de prueba (`Vista Administrador` / `Vista Operador`).
  - Mostrar usuario autenticado, badge de rol y botón "Cerrar sesión".
  - Conectar el indicador de tasa USD/VES y `RateDialog` a los endpoints reales (`GET /current`, `POST /manual` y `POST /sync-bcv`), mostrando controles de edición/sincronización solo a `ADMIN`.
- [ ] 3.7 Actualizar/agregar pruebas en `frontend/src/test/` y ejecutar `npm test` y `npm run build` en `frontend/` para confirmar compilación limpia sin errores.
