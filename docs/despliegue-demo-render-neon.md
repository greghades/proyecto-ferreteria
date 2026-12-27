# Despliegue Demo en la Nube — Render Free + Neon PostgreSQL (`pgvector`)

Esta guía explica cómo publicar una demo HTTPS pública de **Ferretería V&M** con costo **$0/mes** usando **Neon PostgreSQL** (con `pgvector` nativo) y **Render Free** (2 servicios web Docker: `ferreteria-vm-app` y `ferreteria-vm-n8n`).

> **Alcance del demo en la nube:**
> - **Incluido:** App Core completa (POS, Catálogo, Inventario, Compras/CxP, Clientes/CxC, Tasa BCV, Resumen de Caja), **Modo Demo** (`APP_DEMO_MODE=true`) con datos realistas precargados y acceso rápido en `/login`, y **Asistente IA** (`n8n` + `pgvector` + Gemini) para el chat administrativo (`/asistente`).
> - **Fuera de alcance en Render Free:** **Evolution API** (sesión WhatsApp QR en vivo), ya que mantiene estado en disco/memoria que se pierde al dormir el contenedor y excede la RAM gratuita. En `/asistente`, la pestaña *Monitor WhatsApp* muestra conversaciones de muestra precargadas y degrada con un error controlado si se intenta enviar una respuesta manual sin Evolution API conectado.

---

## 1. Crear el proyecto y las 3 bases de datos en Neon

1. Crea una cuenta gratuita en [neon.tech](https://neon.tech) y crea un proyecto (ej. `ferreteria-vm-demo`).
2. En el panel de Neon (**Databases**), crea estas 3 bases de datos dentro del mismo proyecto:
   - `ferreteria_vm` — Base principal de la App Core (tablas gestionadas por Flyway `V1`–`V9`).
   - `n8n_db` — Persistencia de workflows y credenciales de `n8n` (para sobrevivir suspensiones en Render Free).
   - `ferreteria_ai` — Base vectorial (`pgvector`) y trazabilidad RAG para Gemini.
3. Abre el **SQL Editor** de Neon, selecciona la base de datos **`ferreteria_ai`** y ejecuta todo el contenido de:
   - [`deploy/render/neon-init.sql`](../deploy/render/neon-init.sql)
   - El script es **idempotente** (`IF NOT EXISTS`): puede ejecutarse varias veces sin error y crea la extensión `vector` más las tablas `rag_documents`, `ai_conversations` y `ai_messages` con índices HNSW/GIN (768 dimensiones).
4. Copia los datos de conexión de Neon (host sin `https://`, usuario y contraseña):
   - Host ejemplo: `ep-xxxx-xxxx.us-east-2.aws.neon.tech`
   - Cadena JDBC para `ferreteria_vm`:
     ```text
     jdbc:postgresql://<HOST_NEON>/ferreteria_vm?sslmode=require
     ```

---

## 2. Importar el Blueprint en Render (`render.yaml`)

1. Sube este repositorio a GitHub.
2. En [render.com](https://render.com), ve a **New → Blueprint** y selecciona tu repositorio.
3. Render detectará automáticamente [`render.yaml`](../render.yaml) y creará dos servicios web Free:
   - `ferreteria-vm-app` (Docker raíz, health check: `/api/health`)
   - `ferreteria-vm-n8n` (Docker `deploy/render/n8n/Dockerfile`, health check: `/healthz`)

---

## 3. Cargar los secretos en Render

Render pedirá los valores marcados como `sync: false`.

### Servicio `ferreteria-vm-app`

| Variable | Valor / Ejemplo |
|---|---|
| `APP_DEMO_MODE` | `"true"` (ya fijado en `render.yaml`) |
| `DB_URL` | `jdbc:postgresql://<HOST_NEON>/ferreteria_vm?sslmode=require` |
| `DB_USER` | Usuario de Neon |
| `DB_PASSWORD` | Contraseña de Neon |
| `APP_JWT_SECRET` | Cadena aleatoria de al menos 32 caracteres |
| `AGENT_API_KEY` | Clave secreta compartida con los workflows de `n8n` |
| `AI_WEBHOOK_SECRET` | Secret compartido para validar webhooks hacia `n8n` |
| `N8N_BASE_URL` | URL pública de tu servicio `n8n` (ej. `https://ferreteria-vm-n8n.onrender.com`) |
| `APP_CORS_ALLOWED_ORIGINS` | Opcional: URL pública de la app (ej. `https://ferreteria-vm-app.onrender.com`) |

### Servicio `ferreteria-vm-n8n`

| Variable | Valor / Ejemplo |
|---|---|
| `DB_POSTGRESDB_HOST` | `<HOST_NEON>` (solo el dominio, **sin** `https://` ni puerto) |
| `DB_POSTGRESDB_USER` | Usuario de Neon |
| `DB_POSTGRESDB_PASSWORD` | Contraseña de Neon |
| `N8N_ENCRYPTION_KEY` | Cadena aleatoria fija (si cambia, `n8n` no podrá descifrar credenciales guardadas) |
| `WEBHOOK_URL` | `https://ferreteria-vm-n8n.onrender.com/` (con barra final) |
| `N8N_HOST` | `ferreteria-vm-n8n.onrender.com` |

> **Nota:** En `ferreteria-vm-app`, las variables `DB_POOL_MAX_SIZE=5`, `DB_POOL_MIN_IDLE=1`, `DB_POOL_MAX_LIFETIME_MS=300000` y `DB_POOL_CONNECTION_TIMEOUT_MS=20000` ya están preconfiguradas en `render.yaml` para convivir con el *scale-to-zero* de Neon Free y el límite de 512 MB RAM de Render Free.

---

## 4. Configurar los workflows de `n8n` y Gemini

1. Espera a que `ferreteria-vm-n8n` termine de desplegar y esté en estado **Live** (`/healthz` responde `200 OK`).
2. Abre la URL de `ferreteria-vm-n8n`, crea tu usuario propietario de `n8n` y configura las credenciales:
   - **Google Gemini API Key** (para chat y embeddings `text-embedding-004` de 768 dimensiones).
   - **Postgres (`ferreteria_ai`)** apuntando a Neon (`SSL: require`, base `ferreteria_ai`).
   - **HTTP Header Auth** (`X-Agent-Api-Key`) con el mismo valor de `AGENT_API_KEY` de `ferreteria-vm-app`.
3. Importa y activa los workflows desde `ai/n8n/`, actualizando la URL base del backend hacia la URL HTTPS de `ferreteria-vm-app`.

---

## 5. Verificar el Modo Demo

1. Abre la URL HTTPS de `ferreteria-vm-app` (ej. `https://ferreteria-vm-app.onrender.com`).
2. El primer arranque ejecuta Flyway (`V1`–`V9`) y, al detectar `APP_DEMO_MODE=true` con el catálogo vacío, `DemoDataSeeder` siembra automáticamente:
   - 13 productos realistas de ferretería (incluyendo ofertas en divisas y alertas de stock bajo).
   - Existencias iniciales trazadas en `inventory_movements` (cero stock negativo).
   - 3 clientes, 2 proveedores, 2 compras confirmadas (contado y crédito CxP).
   - 3 ventas (contado USD, pago mixto USD+VES y crédito moneda única CxC).
   - 2 conversaciones de WhatsApp de muestra y 2 notificaciones admin no leídas.
3. En `/login` verás la tarjeta **Modo Demo** con dos botones de un clic:
   - **Entrar como Admin** (`admin` / `Admin123*`) → redirige a `/`.
   - **Entrar como Operador** (`operador` / `Operador123*`) → redirige a `/catalogo`.

---

## 6. Operación y mantenimiento mínimo

### Evitar *cold starts* durante entrevistas (opcional)
Render Free suspende el contenedor tras **15 minutos sin tráfico HTTP** (el primer request luego tarda ~30–60 s en despertar). Si deseas respuesta instantánea durante una semana de entrevistas, configura un ping HTTP gratuito (ej. **UptimeRobot** o **cron-job.org**) cada **14 minutos** hacia:
- `https://ferreteria-vm-app.onrender.com/api/health`
- (Opcional) `https://ferreteria-vm-n8n.onrender.com/healthz`

### Reiniciar los datos demo a estado limpio
Si un visitante modifica datos en el demo compartido y quieres volver al estado inicial:
1. En el **SQL Editor** de Neon, sobre `ferreteria_vm`, vacía el esquema público (o elimina y recrea la base `ferreteria_vm`).
2. En Render, reinicia manualmente `ferreteria-vm-app` (**Manual Deploy → Restart service**).
3. Flyway y `DemoDataSeeder` reconstruirán el esquema y todos los datos demo automáticamente.

### Desactivar Modo Demo (producción)
Cambia `APP_DEMO_MODE=false` (o elimina la variable): `DemoDataSeeder` no se registra como bean y `GET /api/auth/demo-config` responde `{ "demoMode": false, "accounts": [] }`, ocultando por completo la tarjeta en `/login`.
