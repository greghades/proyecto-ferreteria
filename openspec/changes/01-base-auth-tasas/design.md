# Diseño Técnico: 01-base-auth-tasas

## Contexto
- **Entorno:** Aplicación web local (*offline-first* en Windows) con PostgreSQL local, backend en Java + Spring Boot y frontend en React 19 + TanStack Start/Router + Tailwind CSS v4 + shadcn/ui (`frontend/`).
- **Invariantes a cumplir:**
  - `BigDecimal` en Java y `NUMERIC(14,4)` en PostgreSQL para tasas y montos; prohibido `float`/`double`.
  - Seguridad validada en backend (`@PreAuthorize` / `SecurityFilterChain`), nunca solo en frontend.
  - Fallo silencioso/no bloqueante en consulta BCV cuando no hay conexión a Internet.
  - No romper las vistas todavía respaldadas por estado local en `frontend/` (Catálogo, Inventario, POS, Compras) durante este slice; su migración ocurre en los Slices 2 al 7.

## Decisiones de Arquitectura

### 1. Estructura del Proyecto `backend/`
- **Build tool:** Maven (`pom.xml`) con Java 21 y Spring Boot 3.4.x.
- **Dependencias principales:** `spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`, `spring-boot-starter-validation`, `flyway-core`, `flyway-database-postgresql`, `postgresql`, `jjwt-api` / `jjwt-impl` / `jjwt-jackson`, `spring-boot-starter-test`, `spring-security-test`, `h2` (solo alcance `test` con modo `PostgreSQL` para ejecutar `mvn test` sin requerir Docker ni red).
- **Paquete base:** `com.ferreteriavm.api`
  - `config/`: `SecurityConfig`, `CorsConfig`, `JacksonConfig`, `AppProperties` (JWT secret/TTL, BCV URL/timeout).
  - `common/`: `ApiErrorResponse`, `GlobalExceptionHandler`, excepciones de dominio (`BusinessException`, `ResourceNotFoundException`).
  - `security/`: `JwtService`, `JwtAuthenticationFilter`, `CustomUserDetailsService`, `AuthenticatedUser`.
  - `auth/`: `Role`, `User`, `RoleRepository`, `UserRepository`, `AuthService`, `AuthController`, DTOs (`LoginRequest`, `LoginResponse`, `UserInfoResponse`).
  - `exchangerate/`: `ExchangeRate`, `ExchangeRateSource` (`BCV`, `MANUAL`), `ExchangeRateRepository`, `BcvRateClient`, `BcvStartupSyncListener`, `ExchangeRateService`, `ExchangeRateController`, DTOs.
  - `paymentmethod/`: `PaymentMethod`, `PaymentMethodRepository` (entidad y repositorio listos sobre el seed de 6 métodos; exposición read-only básica si se requiere).
  - `audit/`: `AuditLog`, `AuditLogRepository`, `AuditService`.
  - `settings/`: `SystemSetting`, `SystemSettingRepository`.

### 2. Esquema SQL Inicial (`V1__init_base_auth_rates.sql`)
Ubicación: `backend/src/main/resources/db/migration/V1__init_base_auth_rates.sql`
- `roles (id BIGSERIAL PK, name VARCHAR(32) UNIQUE NOT NULL)`
  - Seed: `'ADMIN'`, `'OPERATOR'`.
- `users (id BIGSERIAL PK, role_id BIGINT NOT NULL FK -> roles, username VARCHAR(64) UNIQUE NOT NULL, password_hash VARCHAR(255) NOT NULL, full_name VARCHAR(120) NOT NULL, is_active BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW())`
  - Seed inicial de prueba (hashes BCrypt generados determinísticamente):
    - `admin` / `Admin123*` (rol `ADMIN`, nombre `Administrador V&M`)
    - `operador` / `Operador123*` (rol `OPERATOR`, nombre `Operador Mostrador`)
- `exchange_rates (id BIGSERIAL PK, reference_date DATE NOT NULL, source VARCHAR(16) NOT NULL CHECK (source IN ('BCV', 'MANUAL')), rate_ves_per_usd NUMERIC(14,4) NOT NULL CHECK (rate_ves_per_usd > 0), recorded_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), created_by_user_id BIGINT NULL FK -> users)`
  - Índice en `(recorded_at DESC, id DESC)` para obtener la tasa vigente de forma inmediata.
  - Seed inicial opcional: una tasa base inicial (`MANUAL`, p. ej. `60.0000`) o configurable para que la app siempre arranque con una tasa válida aun 100% offline.
- `payment_methods (id BIGSERIAL PK, name VARCHAR(64) UNIQUE NOT NULL, currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES')), is_active BOOLEAN NOT NULL DEFAULT TRUE)`
  - Seed obligatorio de 6 métodos: `Zelle` (`USD`), `Binance` (`USD`), `Efectivo USD` (`USD`), `Punto de Venta` (`VES`), `Transferencia VES` (`VES`), `Efectivo VES` (`VES`).
- `audit_logs (id BIGSERIAL PK, user_id BIGINT NULL FK -> users, entity_type VARCHAR(64) NOT NULL, entity_id BIGINT NULL, action VARCHAR(64) NOT NULL, old_values TEXT NULL, new_values TEXT NULL, reason TEXT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW())`
  - Nota: se usa `TEXT` para `old_values`/`new_values` (serializado como JSON) para mantener compatibilidad limpia con JPA y pruebas H2/PostgreSQL (permitido explícitamente en `02-modelo-datos.md`: `JSONB`/`TEXT`).
- `system_settings (id BIGSERIAL PK, setting_key VARCHAR(100) UNIQUE NOT NULL, setting_value TEXT NOT NULL, updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW())`
  - Seed básico: `company_name` = `'Ferretería V&M'`, `company_slogan` = `'Construimos tus sueños'`.

### 3. Autenticación JWT y Seguridad
- **Stateless:** `SessionCreationPolicy.STATELESS`.
- **Token JWT:** Firmado con HMAC-SHA256 (`HS256`), secreto configurable por variable de entorno (`APP_JWT_SECRET`) con valor por defecto seguro para desarrollo local; expiración configurable (p. ej. 12 horas para jornada completa de mostrador).
- **Claims:** `sub` (`username`), `uid` (`userId`), `role` (`ADMIN` | `OPERATOR`), `fullName`.
- **Rutas públicas:** `POST /api/auth/login`, `GET /api/health` (verificación básica).
- **Rutas autenticadas (`ADMIN` y `OPERATOR`):** `GET /api/auth/me`, `GET /api/exchange-rates/current`, `GET /api/exchange-rates/history`.
- **Rutas exclusivas `ADMIN`:** `POST /api/exchange-rates/manual`, `POST /api/exchange-rates/sync-bcv`.
- **CORS:** Permitir orígenes locales de Vite (`http://localhost:5173`, `http://localhost:3000`, `http://127.0.0.1:5173`).

### 4. Estrategia de Consulta BCV Offline-First
- `BcvRateClient` realiza una petición HTTP con timeout corto (p. ej. 4 segundos de conexión y lectura) a un endpoint configurable (`app.bcv.url`, por defecto una fuente oficial/pública BCV configurable).
- `BcvStartupSyncListener` escucha `ApplicationReadyEvent` cuando `app.bcv.sync-on-startup=true` (`false` por defecto en `application-test.yml` para pruebas rápidas/aisladas, activable en el test específico de arranque offline) y ejecuta la consulta dentro de un bloque `try/catch (Exception)` con timeout corto. Ante cualquier error de red, timeout o parseo, solo registra `WARN` en los logs sin detener el arranque de Spring Boot ni alterar la última tasa guardada en `exchange_rates`.
- Si falla la red, hay timeout, certificado inválido o respuesta no parseable:
  - Captura la excepción, registra un `WARN` en logs del servidor y devuelve `Optional.empty()` (nunca lanza excepción no controlada al arranque).
  - En `POST /api/exchange-rates/sync-bcv`, responde HTTP `200` con `{ synced: false, offlineFallback: true, currentRate: ..., message: "No se pudo consultar el BCV (modo offline o servicio no disponible). Se mantiene la última tasa registrada." }` para que el frontend muestre un aviso no bloqueante sin romper la UI.
- Al guardar una tasa nueva (`MANUAL` o `BCV`), siempre se inserta un nuevo registro en `exchange_rates` (nunca se sobrescriben registros históricos, preservando la inmutabilidad) y se inserta una entrada en `audit_logs`.

### 5. Integración en `frontend/`
- **Identidad Visual (`src/styles.css` y `__root.tsx`):**
  - Reemplazar tokens `oklch` de `:root` y `.dark` a la paleta **Ferretería V&M**:
    - `--primary`: Naranja V&M (`#EA580C` / `#F26B00` en `oklch`) con `--primary-foreground` blanco.
    - `--sidebar`: Gris Carbón (`#27272A` en `oklch`), `--sidebar-primary`: Naranja V&M, `--sidebar-accent`: Gris Carbón elevado (`#3F3F46`).
    - `--background`: Blanco hueso (`#F4F4F5`), `--card`: Blanco puro (`#FFFFFF`), `--border`: `#E4E4E7`.
    - `--success`: Verde (`#16A34A`), `--warning`: Ámbar (`#D97706`), `--destructive`: Rojo (`#DC2626`).
  - Actualizar título del documento en `__root.tsx` y helper `meta()` en `AppShell.tsx` a `Ferretería V&M — Gestión y POS`.
  - Mostrar `/logo-vm.png` en Login y cabecera del Sidebar (con fallback limpio al ícono/monograma V&M si la imagen aún no fue copiada a `frontend/public/logo-vm.png`).
- **Cliente HTTP (`frontend/src/services/api.ts`):**
  - Base URL configurable vía `import.meta.env.VITE_API_URL ?? "http://localhost:8080"`.
  - Adjunta `Authorization: Bearer <token>` automáticamente desde `localStorage` (solo en cliente, seguro con SSR de TanStack Start verificando `typeof window !== "undefined"`).
  - Si recibe `401 Unauthorized` en endpoints autenticados, limpia sesión local y redirige a `/login`.
- **Autenticación y Sesión (`frontend/src/lib/auth.tsx` + `frontend/src/routes/login.tsx`):**
  - Contexto `AuthProvider` que hidrata sesión con `GET /api/auth/me` si hay token almacenado.
  - Ruta `/login` con formulario `username` + `password`, logo de Ferretería V&M, eslogan *"Construimos tus sueños"* y manejo de errores (`401` credenciales inválidas / usuario inactivo).
  - Mientras no haya sesión válida (y fuera de `/login`), redirigir a `/login` sin renderizar `AppShell`.
  - Sincronizar `role` y `user` en `StoreProvider` (`frontend/src/lib/store.tsx`) a partir de `AuthProvider` (mapeando `ADMIN` -> `"admin"`, `OPERATOR` -> `"operador"`) para que las vistas aún en mock data sigan respetando el rol real autenticado.
- **Barra Superior (`AppShell.tsx`):**
  - Eliminar completamente el `role="group" aria-label="Selector de rol"`.
  - Mostrar chip del usuario autenticado (`fullName`, badge `ADMIN` / `OPERATOR`) y botón "Cerrar sesión".
  - Conectar el indicador de tasa USD/VES al backend (`GET /api/exchange-rates/current`), mostrando monto en `Bs.`, fuente (`BCV` / `MANUAL`) y fecha.
  - En `RateDialog` (visible solo para `ADMIN`): permitir ingresar tasa manual (`POST /api/exchange-rates/manual`) y un botón "Consultar BCV" (`POST /api/exchange-rates/sync-bcv`) con feedback no bloqueante vía `sonner`.

## Riesgos y Mitigaciones
- **TanStack Start SSR y `localStorage`:** Al usar TanStack Start, el render inicial puede ocurrir en SSR donde `window`/`localStorage` no existen. Mitigación: acceder a `localStorage` exclusivamente dentro de `useEffect` o funciones con guard `typeof window !== "undefined"`, y mantener `app-routing.test.tsx` pasando.
- **Ausencia de `frontend/public/logo-vm.png`:** El archivo aún no está en el repo. Mitigación: referenciar `/logo-vm.png` en `<img>` con `onError` que muestre un badge estilizado `V&M` en Naranja V&M hasta que el usuario agregue el archivo PNG definitivo.
- **Formato de respuesta BCV externo:** El sitio web del BCV puede cambiar su HTML o estar caído. Mitigación: `BcvRateClient` aislado detrás de una interfaz con parser defensivo y timeout corto, más pruebas unitarias con cliente simulado (online exitoso, timeout/offline, respuesta inválida).
