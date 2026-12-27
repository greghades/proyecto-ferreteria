# Proposal

## Why

El sistema **Ferretería V&M** está diseñado originalmente para operar de forma local (*offline-first* en Windows LAN), lo que impide compartirlo fácilmente con reclutadores técnicos mediante una URL pública HTTPS. Necesitamos preparar un despliegue en la nube estable, reproducible y de mantenimiento mínimo (costo $0 en **Render Free + Neon PostgreSQL** con `pgvector`) que permita demostrar tanto la aplicación core (POS, Inventario, Compras, CxC/CxP, Tasa BCV) como el Asistente IA (`n8n` + `pgvector` + Gemini), con datos realistas precargados desde el primer acceso.

## What Changes

- **Empaquetado Docker multi-stage de la App Core (`Dockerfile`)**: Compila el frontend en modo SPA standalone (`STANDALONE_SPA=1`), lo embebe en Spring Boot (mismo origen HTTPS, cero problemas de CORS) y ejecuta el JAR sobre `eclipse-temurin:21-jre-alpine` optimizado para el límite de 512 MB RAM de Render Free, escuchando en `${PORT:8080}`.
- **Servicio `n8n` contenerizado para Render (`deploy/render/n8n/Dockerfile`)**: Configura `n8n` persistiendo sus workflows y credenciales en Neon PostgreSQL (`n8n_db` vía SSL) para sobrevivir reinicios o suspensión por inactividad en Render Free, y conectado a la base vectorial `ferreteria_ai` (`pgvector` nativo de Neon) para RAG con Gemini.
- **Infraestructura como Código (`render.yaml`) y SQL de inicialización para Neon (`deploy/render/neon-init.sql`)**: Blueprint reproducible en 1 clic en Render con ambos servicios (`ferreteria-vm-app` y `ferreteria-vm-n8n`), health checks (`/api/health` y `/healthz`), variables de entorno documentadas y script idempotente para crear/inicializar `ferreteria_ai` con `pgvector` en Neon.
- **Modo Demo opt-in (`APP_DEMO_MODE=true`) en Backend**:
  - `DemoDataSeeder` idempotente (ejecutado al arranque solo cuando `app.demo.enabled=true` y el catálogo está vacío) que siembra productos realistas de ferretería, existencias vía `inventory_movements` (respetando cero stock negativo y `BigDecimal`), alertas de stock bajo, clientes, proveedores, ventas de contado/crédito, compras, conversaciones de WhatsApp de muestra y notificaciones del panel admin.
  - Endpoint público `GET /api/auth/demo-config` que devuelve las credenciales de demostración (`admin` / `operador`) **únicamente** cuando `APP_DEMO_MODE=true` (en modo normal devuelve `demoMode: false` y lista vacía).
- **Tarjeta de acceso rápido Demo en `/login` (Frontend)**: Cuando `/api/auth/demo-config` responde `demoMode: true`, muestra un bloque discreto de "Modo Demo" con botones de un clic para autenticarse realmente vía `POST /api/auth/login` como Administrador u Operador, y un banner informativo sutil indicando que es un entorno de demostración.
- **Guía de despliegue y operación mínima (`docs/despliegue-demo-render-neon.md`)**: Paso a paso para crear las bases en Neon, importar el Blueprint en Render, cargar secretos (JWT, API keys, Gemini), importar workflows en `n8n` y configurar opcionalmente un ping HTTP gratuito (ej. UptimeRobot) si se desean evitar *cold starts* durante entrevistas.
- **Fuera de alcance explícito**: Evolution API (sesión WhatsApp QR en vivo) no se despliega en Render Free por su estado efímero y consumo de RAM; el Monitor WhatsApp en el demo muestra conversaciones precargadas y degrada con mensaje claro si se intenta responder sin Evolution API conectado.

## Capabilities

### New Capabilities
- `cloud-demo-deployment`: Empaquetado Docker multi-stage (App Core single-container + `n8n`), Blueprint IaC (`render.yaml`) para Render Free + Neon PostgreSQL (`pgvector`), ajuste de memoria JVM/SSL y documentación de despliegue sin mantenimiento.
- `demo-mode-seeding`: Modo demo opt-in (`APP_DEMO_MODE=true`) con precarga idempotente de datos realistas de negocio + trazabilidad de inventario/ventas/IA y endpoint `/api/auth/demo-config` para acceso rápido en `/login` sin alterar el flujo de autenticación JWT ni el modo producción local.

### Modified Capabilities
<!-- Ninguna capacidad existente cambia sus requisitos normativos; el comportamiento por defecto (APP_DEMO_MODE=false) mantiene intactos auth-rbac, ui-branding-session y local-packaging-deployment. -->

## Impact

- **Infraestructura / Raíz del repo**: Nuevos archivos `Dockerfile`, `.dockerignore`, `render.yaml`, `deploy/render/n8n/Dockerfile`, `deploy/render/neon-init.sql`, `docs/despliegue-demo-render-neon.md`.
- **Backend (`backend/`)**:
  - `application.yml` y `AppProperties.java`: soporte de `SERVER_PORT` / `PORT` (Render), pool Hikari conservador para Neon Free y propiedad `app.demo.enabled` (`APP_DEMO_MODE`, default `false`).
  - `SecurityConfig.java`: permitir `GET /api/auth/demo-config` como público.
  - `AuthController.java`: endpoint `GET /api/auth/demo-config`.
  - Nuevo paquete/clase `DemoDataSeeder` con tests unitarios/integración verificando idempotencia, invariantes de inventario (`inventory_movements`, `BigDecimal`) y desactivación total cuando `app.demo.enabled=false`.
- **Frontend (`frontend/`)**:
  - `services/api.ts`: tipo `DemoConfigDto` y función `fetchDemoConfig()`.
  - `routes/login.tsx`: bloque condicional de credenciales demo con acceso rápido en 1 clic (solo visible cuando `demoMode === true`).
- **Backlog (`docs/mvp-backlog.md`)**: Registrar el nuevo slice `18-despliegue-demo-render-neon` al aprobar/archivar.
