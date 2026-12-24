# Infraestructura IA: n8n + PostgreSQL (`pgvector`) + Túnel HTTPS

Este stack ejecuta **n8n** y **PostgreSQL con `pgvector`** en un entorno Docker completamente aislado del ERP (`docker-compose.yml`, puerto `5432` y backend `8080`).

- **`ai-postgres`:** `pgvector/pgvector:pg16` en `127.0.0.1:5433` con dos bases lógicas:
  - `n8n_db`: persistencia interna de workflows y credenciales de `n8n`.
  - `ferreteria_ai`: extensión `vector`, tabla `rag_documents` (`vector(768)` para Google Gemini `text-embedding-004` + índice HNSW) y tablas base `ai_conversations` / `ai_messages`.
- **`n8n`:** puerto `5678`, con `extra_hosts: host.docker.internal:host-gateway` listo para comunicarse con el ERP local (`http://host.docker.internal:8080`).
- **Túnel HTTPS gratuito para demo:** soporte para **ngrok** (perfil Docker `--profile ngrok` o binario local) y **túnel SSH reverso** (`localhost.run` o VPS propio).

---

## 1. Requisitos Previos

1. **Docker Engine / Docker Desktop** con `docker compose` v2+.
2. **Cuenta gratuita de Google AI Studio** para obtener `GEMINI_API_KEY` (`gemini-2.5-flash` y `text-embedding-004`).
3. **Para exposición pública en demo (elige una):**
   - **Opción A (Recomendada): ngrok** — cuenta gratuita en ngrok.com con `NGROK_AUTHTOKEN` y 1 dominio estático gratuito (`*.ngrok-free.app`).
   - **Opción B (Sin registro): Túnel SSH** — cliente `ssh` instalado (`nokey@localhost.run` o un VPS propio).

---

## 2. Configuración Inicial (`.env.ai`)

1. Copia la plantilla a `.env.ai` (archivo ignorado por Git):
   ```bash
   cp .env.ai.example .env.ai
   ```
2. Genera una llave de cifrado segura para `n8n`:
   ```bash
   openssl rand -hex 32
   ```
3. Edita `.env.ai` y completa al menos:
   - `AI_POSTGRES_PASSWORD`: contraseña segura para PostgreSQL IA.
   - `N8N_ENCRYPTION_KEY`: la llave generada en el paso anterior.
   - `GEMINI_API_KEY`: tu clave de Google AI Studio.
   - `N8N_WEBHOOK_URL`:
     - Si usarás **ngrok** con dominio estático: `https://tu-dominio.ngrok-free.app` (y configura `NGROK_AUTHTOKEN` y `NGROK_DOMAIN`, con `N8N_SECURE_COOKIE=true`).
     - Si solo probarás en **localhost sin HTTPS**: `http://localhost:5678`, `N8N_PROTOCOL=http` y `N8N_SECURE_COOKIE=false`.

---

## 3. Arranque, Parada y Reseteo (Sin Tocar el ERP)

- **Levantar stack base (`ai-postgres` + `n8n`):**
  ```bash
  docker compose -f docker-compose.ai.yml --env-file .env.ai up -d
  ```
- **Ver estado y logs:**
  ```bash
  docker compose -f docker-compose.ai.yml --env-file .env.ai ps
  docker compose -f docker-compose.ai.yml --env-file .env.ai logs -f n8n
  ```
- **Detener sin perder datos:**
  ```bash
  docker compose -f docker-compose.ai.yml --env-file .env.ai down
  ```
- **Reseteo completo (borra volúmenes IA, NO toca `pgdata` del ERP):**
  ```bash
  docker compose -f docker-compose.ai.yml --env-file .env.ai down -v
  ```

---

## 4. Verificación Automatizada

Ejecuta el script de verificación para comprobar contenedores saludables, `n8n /healthz`, extensión `vector`, tablas base y prueba de similitud coseno `vector(768)` (con `ROLLBACK` limpio):

```bash
./scripts/verify-ai-infra.sh
```

---

## 5. Configurar Credenciales dentro de `n8n`

Accede a `http://localhost:5678` (o a tu URL HTTPS de ngrok), crea la cuenta de propietario inicial y configura dos credenciales en **Credentials → Add Credential**:

1. **Postgres (`ferreteria_ai`):**
   - **Host:** `ai-postgres`
   - **Port:** `5432`
   - **Database:** `ferreteria_ai`
   - **User / Password:** los valores `AI_POSTGRES_USER` y `AI_POSTGRES_PASSWORD` de `.env.ai`.
2. **Google Gemini (PaLM) API:**
   - **API Key:** tu `GEMINI_API_KEY` de `.env.ai` (se usará en los Slices 15 y 16 para `gemini-2.5-flash` y `text-embedding-004`).

---

## 6. Levantar el Túnel HTTPS para Demo

### Opción A: ngrok (Recomendado por dominio estático)
- **Linux / WSL:**
  ```bash
  ./scripts/start-ai-tunnel.sh ngrok
  ```
- **Windows PowerShell:**
  ```powershell
  .\scripts\start-ai-tunnel.ps1 -Mode ngrok
  ```
- Inspector local de tráfico: `http://127.0.0.1:4040`.

### Opción B: Túnel SSH reverso (Sin cuenta)
- **Linux / WSL:**
  ```bash
  ./scripts/start-ai-tunnel.sh ssh
  ```
- **Windows PowerShell:**
  ```powershell
  .\scripts\start-ai-tunnel.ps1 -Mode ssh
  ```
- Copia la URL `https://...` impresa en consola, colócala en `N8N_WEBHOOK_URL` dentro de `.env.ai` y recrea `n8n`:
  ```bash
  docker compose -f docker-compose.ai.yml --env-file .env.ai up -d n8n
  ```

---

## 7. Probar el Workflow Smoke-Test (`00-health-check.json`)

1. En `n8n`, ve a **Workflows → Import from File** y selecciona `ai/n8n/workflows/00-health-check.json`.
2. Abre el nodo **Check pgvector** y selecciona tu credencial Postgres (`ferreteria_ai`).
3. Guarda y activa el workflow (**Active**).
4. Prueba el endpoint (en local o mediante tu URL pública HTTPS):
   ```bash
   curl -fsS http://localhost:5678/webhook/ai-health
   ```
   Debe responder `200 OK` con JSON indicando `"status": "ok"`, `"database": "ferreteria_ai"` y `"pgvector_version"`.
