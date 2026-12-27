# Design

## Context

La aplicación **Ferretería V&M** ya cuenta con empaquetado *same-origin* (frontend React/Vite SPA embebido en Spring Boot `static/`, Slice 12), health check público (`GET /api/health`), migraciones Flyway `V1`–`V9`, integración `n8n` + `pgvector` + Gemini (Slices 14–17) y credenciales base en `V1` (`admin` / `operador`). Ver `proposal.md` para la motivación de exponer un ambiente demo público estable y de costo $0 para reclutadores.

Restricciones técnicas clave del entorno objetivo (**Render Free + Neon Free**):
- **Render Free Web Service**: 512 MB RAM, 0.1 CPU, disco efímero (se pierde al reiniciar/dormir), suspensión automática tras 15 min sin tráfico HTTP, puerto dinámico inyectado en variable `PORT`, HTTPS automático.
- **Neon PostgreSQL Free**: 0.5 GB almacenamiento compartido por proyecto, soporte nativo de `pgvector`, conexiones SSL obligatorias (`sslmode=require`), soporta múltiples bases de datos dentro de un mismo cluster (`ferreteria_vm`, `n8n_db`, `ferreteria_ai`).

## Goals / Non-Goals

**Goals:**
- Desplegar App Core + Asistente IA (`n8n` + `pgvector`) con $0/mes y mantenimiento mínimo usando Blueprint IaC (`render.yaml`).
- Garantizar estabilidad dentro de 512 MB RAM tanto para Spring Boot + SPA como para `n8n`.
- Asegurar que ningún dato ni workflow de `n8n` se pierda cuando Render suspenda o reinicie los contenedores (todo el estado vive en Neon PostgreSQL).
- Ofrecer una experiencia inmediata para reclutadores mediante `APP_DEMO_MODE=true` (datos realistas precargados + acceso rápido en `/login`), sin contaminar el modo local/productivo (`APP_DEMO_MODE=false`).

**Non-Goals:**
- Desplegar Evolution API (WhatsApp QR en vivo) en Render Free: mantiene sesiones en disco/memoria que se rompen al dormir el contenedor y requiere vinculación manual de teléfono.
- Configurar dominio personalizado, CDN externo o balanceo multi-región.
- Implementar reseteo automático programado de la base de datos (si se necesita reiniciar los datos demo, basta truncar/recrear la BD en Neon y reiniciar el servicio en Render).

## Decisions

### 1. Single-Container Multi-Stage para App Core (`Dockerfile`)
- **Decisión**: Construir un único contenedor Docker con 3 etapas:
  1. `node:22-alpine`: instala dependencias (`npm ci`) y compila `frontend/` con `npm run build:standalone` (`STANDALONE_SPA=1`).
  2. `maven:3.9-eclipse-temurin-21-alpine`: copia el build estático a `backend/src/main/resources/static/` (normalizando `_shell.html` → `index.html`, igual que `scripts/build-release.sh`) y empaqueta `mvn -B -DskipTests package`.
  3. `eclipse-temurin:21-jre-alpine`: copia solo el JAR, crea usuario no-root `appuser` y arranca con `JAVA_OPTS="-XX:MaxRAMPercentage=70.0 -XX:+UseSerialGC -Djava.security.egd=file:/dev/./urandom"`.
- **Por qué**: Reutiliza exactamente el patrón *same-origin* ya probado en Slice 12. Elimina la necesidad de un servicio frontend separado (Vercel/Netlify), evita desincronización de versiones y elimina configuraciones de CORS entre dominios.
- **Alternativa descartada**: Desplegar frontend en Vercel/Render Static Site y backend aparte — agrega un servicio extra, variables `VITE_API_URL` y CORS sin aportar valor al demo.

### 2. Ajuste de Puerto y Pool JDBC para Render + Neon
- **Decisión**:
  - En `backend/src/main/resources/application.yml`, cambiar `server.port: ${PORT:${SERVER_PORT:8080}}` para respetar automáticamente el `PORT` que inyecta Render sin romper `SERVER_PORT` usado en Windows LAN.
  - Configurar pool Hikari conservador (`maximum-pool-size: ${DB_POOL_MAX_SIZE:5}`, `minimum-idle: ${DB_POOL_MIN_IDLE:1}`, `idle-timeout: 120000`, `max-lifetime: 300000`, `connection-timeout: 20000`) para coexistir bien con el *scale-to-zero* de Neon Free y ahorrar RAM en Render.
- **Por qué**: Neon Free puede tardar 1–3 s en despertar su cómputo tras inactividad y tiene límite de conexiones concurrentes; un pool pequeño con timeout holgado evita errores transitorios de conexión.

### 3. Persistencia de `n8n` y RAG Vectorial en el mismo proyecto Neon
- **Decisión**: Usar un único proyecto Neon con 3 bases de datos lógicas:
  - `ferreteria_vm`: App Core (Flyway `V1`–`V9`).
  - `n8n_db`: Metadatos, workflows y credenciales encriptadas de `n8n`.
  - `ferreteria_ai`: Extensión `vector` (`pgvector`) + tablas `rag_documents`, `ai_conversations`, `ai_messages` inicializadas mediante `deploy/render/neon-init.sql`.
- En `deploy/render/n8n/Dockerfile` se parte de `docker.n8n.io/n8nio/n8n:latest` y se configura un entrypoint ligero que mapea `N8N_PORT=${PORT:-5678}` para compatibilidad con Render, activando `DB_TYPE=postgresdb`, `DB_POSTGRESDB_SSL_ENABLED=true`, `DB_POSTGRESDB_SSL_REJECT_UNAUTHORIZED=false` y `NODE_OPTIONS=--max-old-space-size=384` para no exceder 512 MB RAM.
- **Por qué**: Render Free borra el filesystem local al dormir el contenedor. Sin PostgreSQL externo, `n8n` perdería todos sus workflows y credenciales en cada suspensión. Con Neon, `n8n` es 100% stateless en contenedor y sobrevive cualquier reinicio.

### 4. Modo Demo Opt-In (`APP_DEMO_MODE`) con `DemoDataSeeder` Idempotente
- **Decisión**:
  - Agregar propiedades `app.demo.enabled` (`${APP_DEMO_MODE:false}`) en `AppProperties`.
  - Crear `DemoDataSeeder` (`ApplicationRunner` anotado con `@ConditionalOnProperty(prefix = "app.demo", name = "enabled", havingValue = "true")`) que corre una única vez al arranque dentro de `@Transactional`:
    - Si `productRepository.count() > 0`, retorna inmediatamente sin hacer nada (idempotencia estricta).
    - Si está vacío, usa los servicios/repositorios del dominio (y `BigDecimal` en todos los montos/cantidades) para insertar:
      - ~12 productos realistas de ferretería en categorías existentes (Tornillería, Pinturas, Plomería, Electricidad, Herramientas) con costos, márgenes, precios USD y ofertas en divisas (`offer_price_usd`).
      - Existencias iniciales mediante `inventory_movements` (`ENTRY` / `MANUAL` o `EXCEL_IMPORT`), dejando 2–3 productos por debajo de `minimum_stock` para activar alertas reales en el Dashboard.
      - 3 clientes (incluyendo saldo pendiente de CxC en moneda única USD/VES) y 2 proveedores.
      - 2 compras confirmadas (contado y crédito CxP) y 3 ventas de muestra (contado USD, contado pago mixto USD+VES, y crédito moneda única) que reflejen el Resumen Diario de Caja.
      - 2 conversaciones de WhatsApp de muestra (`BOT_ACTIVE` y `NEEDS_HUMAN`) con mensajes y 2 notificaciones admin no leídas para que la vista `/asistente` luzca completa al instante.
  - Exponer `GET /api/auth/demo-config` (público en `SecurityConfig`):
    - Si `app.demo.enabled=false`: `{ "demoMode": false, "accounts": [] }`.
    - Si `app.demo.enabled=true`: devuelve las cuentas demo (`admin` / `Admin123*`, `operador` / `Operador123*`).
  - En `frontend/src/routes/login.tsx`: consultar `GET /api/auth/demo-config` al montar; si `demoMode === true`, renderizar una tarjeta discreta con botones "Entrar como Admin" y "Entrar como Operador" que llaman a `login(username, password)` (mismo flujo JWT real, cero bypass de seguridad).
- **Por qué**: Mantiene intactas las invariantes de seguridad y negocio, no ensucia la BD de clientes locales y permite a cualquier reclutador explorar todos los roles y pantallas en menos de 10 segundos.

## Risks / Trade-offs

- **[Cold start de 30–60 s en Render Free tras 15 min sin tráfico]** → Mitigación: Documentar en `docs/despliegue-demo-render-neon.md` cómo configurar opcionalmente un monitor gratuito (UptimeRobot / cron-job.org cada 14 min contra `/api/health`) durante semanas activas de entrevistas, y mostrar mensaje claro de espera si el navegador tarda en la primera carga.
- **[Límite de 512 MB RAM en Render Free para JVM + n8n]** → Mitigación: Tuning explícito de JVM (`-XX:MaxRAMPercentage=70.0 -XX:+UseSerialGC`), pool Hikari acotado (`max=5`) y `NODE_OPTIONS=--max-old-space-size=384` en `n8n`.
- **[Reclutadores modificando/borrando datos en el demo compartido]** → Mitigación: Al ser un ambiente momentáneo de portafolio, los cambios son esperables; si se desea restaurar el estado inicial limpio, la guía documenta cómo vaciar `ferreteria_vm` en Neon y reiniciar el servicio en Render para que Flyway + `DemoDataSeeder` reconstruyan el catálogo automáticamente.
- **[Evolution API no desplegado en Render Free]** → Mitigación: El Asistente IA Admin Chat funciona 100% en vivo contra `n8n` + `pgvector` + Gemini, y el Monitor WhatsApp muestra conversaciones y notificaciones demo con degradación controlada al intentar enviar mensajes salientes.

## Migration Plan

1. Crear los artefactos de código, Dockerfiles, `render.yaml`, `deploy/render/neon-init.sql`, `DemoDataSeeder`, endpoint `/api/auth/demo-config`, bloque demo en `/login` y tests automatizados.
2. Verificar localmente: `mvn test`, `npm run build:standalone` y construcción de la imagen Docker (`docker build`).
3. En la nube (paso operativo documentado en `docs/despliegue-demo-render-neon.md`):
   - Crear proyecto en Neon y sus 3 bases (`ferreteria_vm`, `n8n_db`, `ferreteria_ai`), ejecutar `deploy/render/neon-init.sql` en `ferreteria_ai`.
   - Conectar el repositorio GitHub en Render mediante "New Blueprint Instance" (`render.yaml`) y rellenar los secretos (`DB_URL`, `DB_USER`, `DB_PASSWORD`, `APP_JWT_SECRET`, `AGENT_API_KEY`, `AI_WEBHOOK_SECRET`, `N8N_ENCRYPTION_KEY`, etc.).
   - Importar los workflows en `n8n` con la API Key de Gemini y apuntar las credenciales a `ferreteria-vm-app` (HTTPS) y `ferreteria_ai` (Neon).
4. Rollback: Ninguno destructivo; el despliegue local Windows LAN (`deploy/windows/` y `docker-compose.yml`) no se modifica y `APP_DEMO_MODE` permanece `false` por defecto.
