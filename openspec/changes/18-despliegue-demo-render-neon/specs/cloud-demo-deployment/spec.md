# Spec Delta

## Purpose

Define el empaquetado contenerizado reproducible y la configuración de despliegue en la nube (Render Free + Neon PostgreSQL con `pgvector`) para exponer públicamente por HTTPS la aplicación Ferretería V&M (App Core + Asistente IA en `n8n`) con mantenimiento mínimo.

## ADDED Requirements

### Requirement: Empaquetado Docker multi-stage de la aplicación core (Single-Container same-origin)
El proyecto SHALL incluir un `Dockerfile` multi-stage en la raíz del repositorio y un `.dockerignore` que compilen el frontend SPA en modo standalone (`STANDALONE_SPA=1`), lo embeban en el JAR ejecutable de Spring Boot y ejecuten únicamente el runtime JRE 21 optimizado para entornos de memoria restringida (512 MB RAM), escuchando en el puerto inyectado por el entorno (`PORT` o `SERVER_PORT`, con respaldo `8080`).

#### Scenario: Arranque del contenedor con variable PORT inyectada por Render
- **WHEN** se construye la imagen Docker raíz y se ejecuta con `PORT=10000` y una cadena JDBC válida hacia PostgreSQL (con `sslmode=require`)
- **THEN** el contenedor arranca Spring Boot en `0.0.0.0:10000`, ejecuta migraciones Flyway automáticamente, responde `200 OK` en `GET /api/health` y sirve el frontend SPA en `/` y rutas cliente (`/login`, `/catalogo`, `/pos`, `/asistente`) sin requerir un servidor frontend separado ni configuración adicional de CORS

#### Scenario: Imagen runtime libre de herramientas de compilación
- **WHEN** se inspecciona la etapa final de la imagen Docker de la App Core
- **THEN** la imagen final contiene únicamente el JRE 21 y el artefacto JAR ejecutable (sin `node_modules`, sin código fuente frontend ni caché de Maven) y ejecuta el proceso Java con usuario no-root y límites de heap seguros para 512 MB RAM

### Requirement: Servicio n8n contenerizado con persistencia externa en Neon PostgreSQL
El proyecto SHALL incluir una definición Docker para `n8n` (`deploy/render/n8n/Dockerfile`) configurada para persistir sus workflows, ejecuciones y credenciales en una base PostgreSQL externa con TLS (`n8n_db` en Neon) y escuchar en el puerto dinámico de la plataforma (`PORT`), evitando pérdida de estado cuando el contenedor se suspende o reinicia.

#### Scenario: Reinicio o suspensión de n8n sin pérdida de workflows
- **WHEN** el servicio `ferreteria-vm-n8n` se reinicia o despierta tras suspensión por inactividad en Render Free
- **THEN** `n8n` reconecta a Neon PostgreSQL (`DB_TYPE=postgresdb` con SSL habilitado), conserva todos los workflows y credenciales previamente configurados y responde `200 OK` en `GET /healthz`

### Requirement: Blueprint IaC para Render y script de inicialización vectorial para Neon
El proyecto SHALL proveer un archivo `render.yaml` en la raíz que declare los servicios web `ferreteria-vm-app` y `ferreteria-vm-n8n` con sus health checks y variables de entorno requeridas (marcando secretos con `sync: false`), junto con un script SQL idempotente (`deploy/render/neon-init.sql`) para inicializar en Neon la extensión `pgvector` y las tablas RAG (`rag_documents`, `ai_conversations`, `ai_messages`) y una guía operativa en `docs/despliegue-demo-render-neon.md`.

#### Scenario: Inicialización repetida del esquema vectorial en Neon
- **WHEN** un operador ejecuta `deploy/render/neon-init.sql` más de una vez sobre la base `ferreteria_ai` en Neon
- **THEN** la ejecución finaliza sin errores gracias a cláusulas idempotentes (`IF NOT EXISTS`), dejando operativa la extensión `vector` y los índices HNSW/GIN para embeddings de 768 dimensiones

#### Scenario: Degradación controlada sin Evolution API en el entorno demo
- **WHEN** el despliegue demo corre en Render Free sin Evolution API configurado
- **THEN** la aplicación core y el Asistente IA Admin Chat operan normalmente vía HTTPS contra `n8n` + `pgvector`, mientras que un intento de enviar respuesta manual de WhatsApp desde el Monitor devuelve un error controlado (`502 Bad Gateway` con mensaje claro en español) sin afectar la estabilidad del servicio
