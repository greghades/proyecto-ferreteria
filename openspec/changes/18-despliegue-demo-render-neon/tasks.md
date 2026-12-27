# Tasks

## 1. Configuración Backend para Cloud (Render + Neon) y Modo Demo

- [x] 1.1 Actualizar `backend/src/main/resources/application.yml` y `AppProperties.java` para soportar `${PORT:${SERVER_PORT:8080}}`, configurar pool Hikari conservador para Neon Free (`maximum-pool-size`, `minimum-idle`, `connection-timeout`, `max-lifetime`) y añadir la propiedad `app.demo.enabled` (`${APP_DEMO_MODE:false}`); verificar con `cd backend && mvn test-compile`.
- [x] 1.2 Implementar el endpoint público `GET /api/auth/demo-config` en `AuthController` (permitido en `SecurityConfig`), devolviendo `{ "demoMode": false, "accounts": [] }` por defecto y las cuentas demo (`admin` / `operador`) únicamente cuando `app.demo.enabled=true`, junto con pruebas de integración que cubran ambos modos (`APP_DEMO_MODE=false` y `true`); verificar con `cd backend && mvn test -Dtest=AuthDemoConfig*`.
- [x] 1.3 Implementar `DemoDataSeeder` (`ApplicationRunner` condicionado a `@ConditionalOnProperty(prefix = "app.demo", name = "enabled", havingValue = "true")`) que precargue de forma transaccional e idempotente productos realistas de ferretería (con `BigDecimal`), stock inicial trazado vía `inventory_movements` (incluyendo alertas de stock bajo y cero stock negativo), clientes, proveedores, ventas de contado/mixto/crédito, compras confirmadas, conversaciones de WhatsApp y notificaciones admin; añadir tests de integración validando idempotencia, invariantes de inventario y desactivación con `app.demo.enabled=false`, y verificar con `cd backend && mvn test`.

## 2. Frontend: Acceso Rápido de Modo Demo en Login

- [x] 2.1 Añadir el tipo `DemoConfigDto` y la función `fetchDemoConfig()` en `frontend/src/services/api.ts` (sin requerir token) y actualizar `frontend/src/routes/login.tsx` para consultar `/api/auth/demo-config` al cargar: cuando `demoMode === true`, mostrar una tarjeta discreta de "Modo Demo" con botones de un clic ("Entrar como Admin" y "Entrar como Operador") que autentiquen mediante `POST /api/auth/login` (y ocultar por completo el bloque si `demoMode === false` o falla la consulta); verificar con pruebas unitarias y `cd frontend && npm test && npm run build:standalone`.

## 3. Contenerización, Render Blueprint y Neon pgvector

- [x] 3.1 Crear `Dockerfile` multi-stage en la raíz (Node 22 → Maven/JDK 21 embebiendo SPA standalone en `static/` → `eclipse-temurin:21-jre-alpine` con usuario no-root y flags JVM para 512 MB RAM) y `.dockerignore` optimizado; verificar que la sintaxis es válida y que el build de la imagen finaliza limpiamente (`docker build -t ferreteria-vm-demo:local .` si Docker está disponible en el entorno).
- [x] 3.2 Crear `deploy/render/n8n/Dockerfile` basado en `docker.n8n.io/n8nio/n8n:latest` adaptado a `PORT` dinámico de Render, memoria acotada (`NODE_OPTIONS=--max-old-space-size=384`) y persistencia SSL en Neon PostgreSQL, junto con el script idempotente `deploy/render/neon-init.sql` para inicializar `pgvector` y las tablas RAG en `ferreteria_ai`; verificar la estructura de ambos archivos y la idempotencia del SQL.
- [x] 3.3 Crear `render.yaml` en la raíz declarando ambos servicios (`ferreteria-vm-app` y `ferreteria-vm-n8n`), sus health checks (`/api/health` y `/healthz`), variables públicas (`APP_DEMO_MODE=true`, `DB_TYPE=postgresdb`, etc.) y secretos marcados con `sync: false`, y redactar la guía paso a paso `docs/despliegue-demo-render-neon.md` (creación de las 3 BDs en Neon, importación del Blueprint en Render, carga de secretos, importación de workflows `n8n` + Gemini, nota de Evolution API fuera de alcance y ping opcional anti-cold-start); verificar que `render.yaml` es YAML válido y que la guía coincide exactamente con las variables del código.

## 4. Verificación Integral

- [x] 4.1 Ejecutar la suite completa del backend (`cd backend && mvn test`) y los builds del frontend (`cd frontend && npm test && npm run build && npm run build:standalone`) para confirmar cero regresiones en los slices anteriores y que la app funciona tanto con `APP_DEMO_MODE=false` como con `APP_DEMO_MODE=true`.

## Workflow follow-up

- Actualizar `docs/mvp-backlog.md` registrando el slice `18-despliegue-demo-render-neon` como `Completado` al archivar el cambio.
- Archivar el cambio en `openspec/changes/archive/` y sincronizar las specs nuevas en `openspec/specs/` una vez completada la implementación.
