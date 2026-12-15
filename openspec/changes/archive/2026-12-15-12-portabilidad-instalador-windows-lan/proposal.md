# Proposal: 12-portabilidad-instalador-windows-lan

## Why

Actualmente el sistema requiere levantar manualmente PostgreSQL (Docker), el backend Maven/Spring Boot y el servidor Vite del frontend, y el frontend apunta por defecto a `http://localhost:8080`, lo cual impide instalarlo de forma transparente en las PCs Windows 10/11 de un cliente y acceder desde otros equipos de la red local. Empaquetar la aplicación como un único artefacto Java con el frontend SPA embebido, instalado como servicio nativo de Windows junto a PostgreSQL 16 local y un acceso directo modo app en el escritorio, elimina toda intervención técnica del cliente, permite uso multi-equipo en LAN, simplifica actualizaciones futuras a un solo archivo `.jar` y deja la estructura lista para respaldos remotos automáticos al VPS.

## What Changes

- **Empaquetado Single-JAR (Frontend SPA embebido en Spring Boot + Same-Origin LAN):**
  - Configurar modo de build SPA estático para despliegue local en `frontend/` (`vite.config.ts` / script `npm run build:standalone`) para generar activos estáticos servibles sin Node.js en producción, preservando intactos `npm run dev`, `npm test` y el build estándar.
  - Actualizar `getApiBaseUrl()` en `frontend/src/services/api.ts` para usar **mismo origen (`""`, rutas relativas `/api/...`)** en compilaciones de producción cuando `VITE_API_URL` no está definida, eliminando el acoplamiento a `localhost:8080` y permitiendo acceso directo desde cualquier PC/tablet en la red local (`http://<IP-SERVIDOR>:8080`).
  - Configurar Spring Boot (`application.yml`, `SecurityConfig.java`, `SpaFallbackController.java`) para escuchar en `0.0.0.0:${SERVER_PORT:8080}`, servir los archivos estáticos del frontend desde `classpath:/static/` y redirigir rutas SPA (`/login`, `/catalogo`, `/pos`, `/cobrar`, `/inventario`, `/importar`, `/compras`) hacia el documento shell sin abrir ni debilitar la protección JWT/RBAC de `/api/**`.
  - Crear script reproducible de generación de release (`scripts/build-release.sh` y `scripts/build-release.ps1`) que compila el frontend estático, lo incrusta en `backend/src/main/resources/static/`, construye el único ejecutable `ferreteria-vm.jar` y arma la carpeta portable `dist/FerreteriaVM-Release/` lista para llevar al cliente.
- **Instalación Nativa Windows 10/11 sin Docker y Acceso Directo en Escritorio (`deploy/windows/`):**
  - Estandarizar el directorio de instalación en `C:\FerreteriaVM\` (`app\`, `config\ferreteria.env`, `logs\`, `backups\`, `runtime\jre\` opcional) preparado para enchufar respaldos remotos al VPS en un slice futuro.
  - Proveer plantilla de servicio de Windows (`FerreteriaVM.xml` para WinSW, arranque automático con dependencia sobre el servicio `postgresql-x64-16`) que ejecuta el JAR sin ventanas de consola y con recuperación automática tras cortes de luz o reinicios.
  - Proveer script instalador idempotente (`deploy/windows/instalar.ps1`) que:
    - Verifica/configura la base de datos y usuario local en PostgreSQL 16.
    - Genera `C:\FerreteriaVM\config\ferreteria.env` (con `APP_JWT_SECRET` aleatorio seguro y credenciales locales) sin sobrescribir una configuración existente.
    - Registra e inicia el servicio de Windows `FerreteriaVM` y verifica `GET /api/health`.
    - Crea regla de Firewall de Windows permitiendo el puerto `8080` exclusivamente en perfil de red **Privada (LAN)**.
    - Crea el acceso directo en el Escritorio **"Ferretería V&M"** con el ícono oficial abriendo Edge/Chrome en modo ventana dedicada (`--app=http://localhost:8080`) y genera un script ligero `crear-acceso-lan.ps1` para las demás PCs de mostrador en la red local.
- **Actualizador Seguro de 1 Paso (`deploy/windows/actualizar.ps1`):**
  - Automatiza futuras actualizaciones reemplazando solo `ferreteria-vm.jar`: realiza un respaldo preventivo `pg_dump` local en `C:\FerreteriaVM\backups\`, detiene el servicio, guarda `ferreteria-vm.jar.bak`, instala el nuevo JAR, reinicia (Flyway migra automáticamente el esquema), valida `/api/health` y hace **rollback automático** si el nuevo JAR fallara al arrancar.
- **Documentación Operativa (`docs/instalacion-windows-lan.md`):**
  - Guía paso a paso para instalación inicial, acceso desde equipos LAN, verificación de impresora térmica 58 mm y procedimiento de actualización.

## Capabilities

### New Capabilities

- `local-packaging-deployment`: Empaquetado single-JAR con frontend SPA embebido y comunicación *same-origin* para red local (LAN), servicio nativo Windows sin Docker con arranque automático tras reinicios, acceso directo modo app en escritorio y actualizador seguro con respaldo preventivo y rollback automático.

### Modified Capabilities

*(Ninguna — las reglas de negocio, seguridad JWT/RBAC de `/api/**` y pantallas funcionales se mantienen intactas.)*

## Impact

- **Backend:** `application.yml`, `SecurityConfig.java`, nuevo `SpaFallbackController.java` y tests de integración (`SpaRoutingSecurityIntegrationTest.java`).
- **Frontend:** `frontend/vite.config.ts`, `frontend/package.json` (`build:standalone`), `frontend/src/services/api.ts` (`getApiBaseUrl()`).
- **Empaquetado y despliegue:** `scripts/build-release.sh`, `scripts/build-release.ps1`, `deploy/windows/` (`instalar.ps1`, `actualizar.ps1`, `desinstalar.ps1`, `crear-acceso-lan.ps1`, `FerreteriaVM.xml`, `ferreteria.env.example`) y `docs/instalacion-windows-lan.md`.
- **Fuera de alcance respetado:** No se implementa todavía el envío automático cifrado de respaldos al VPS ni el botón `pg_dump` en UI (se deja la arquitectura PostgreSQL 16 local + `C:\FerreteriaVM\backups\` preparada para ese slice posterior).
