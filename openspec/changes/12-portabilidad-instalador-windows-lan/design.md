# Design: 12-portabilidad-instalador-windows-lan

## Context

El cliente operará Ferretería V&M en una **red local (LAN) Windows 10/11** con una PC principal (mostrador/oficina) y equipos secundarios accediendo por navegador, sin exposición a Internet y con respaldo remoto automático al VPS planificado para un slice posterior. Actualmente el frontend (`@lovable.dev/vite-tanstack-config` con TanStack Start + Nitro) compila por defecto para `cloudflare-module`, el cliente HTTP (`api.ts`) apunta por defecto a `http://localhost:8080` y `SecurityConfig` bloquea toda ruta no `/api/auth/login` ni `/api/health`. Ver `proposal.md` para la motivación y `specs/local-packaging-deployment/spec.md` para los requisitos.

## Goals / Non-Goals

**Goals:**
- Unificar frontend y backend en **un único JAR ejecutable** (`ferreteria-vm.jar`) servido por Spring Boot en `0.0.0.0:8080`, eliminando la necesidad de Node.js, Docker Desktop o WSL2 en las PCs Windows de los clientes.
- Garantizar funcionamiento *same-origin* en cualquier IP o nombre de equipo de la red local sin errores de CORS ni referencias a `localhost`.
- Proveer instalación nativa Windows idempotente (`C:\FerreteriaVM\`) con servicio automático de Windows (WinSW + JRE 21 + dependencia de PostgreSQL 16), regla de Firewall solo para red Privada y acceso directo en escritorio en modo ventana dedicada (`--app=`).
- Proveer actualización de 1 paso (`actualizar.ps1`) con respaldo `pg_dump` preventivo, migración automática Flyway, verificación `/api/health` y rollback automático.
- Dejar lista la estructura estándar (`C:\FerreteriaVM\backups\`, `C:\FerreteriaVM\config\ferreteria.env`, PostgreSQL 16 nativo) para conectar en un slice posterior una Tarea Programada de Windows que suba respaldos cifrados al VPS vía *push* saliente.

**Non-Goals:**
- No se implementa todavía el envío automático cifrado de respaldos al VPS ni el botón `pg_dump` desde la interfaz web (diferidos según `docs/context/01-reglas-negocio.md`).
- No se construye un wrapper Electron/Tauri (el modo `--app=` de Microsoft Edge / Google Chrome en Windows ofrece experiencia de ventana nativa sin sumar ~150 MB ni romper la impresión térmica del navegador).
- No se requiere acceso desde Internet ni certificados TLS públicos (operación estrictamente en LAN privada).

## Decisions

1. **Build SPA estático embebido en Spring Boot (`classpath:/static/`):**
   - *Decisión:* Configurar `frontend/vite.config.ts` para detectar `process.env.STANDALONE_SPA === "1"` (activado por `npm run build:standalone`), habilitando `tanstackStart: { spa: { enabled: true }, server: { entry: "server" } }` y `nitro: false` (o extrayendo `dist/client` / `_shell.html` renombrado a `index.html`), y copiando los activos estáticos resultantes hacia `backend/src/main/resources/static/` durante `scripts/build-release.*` (manteniendo `backend/src/main/resources/static/` en `.gitignore` para no contaminar Git con bundles compilados!).
   - *Por qué sobre Docker Desktop o un segundo servicio Node.js:* Reduce la instalación del cliente a 2 servicios nativos de Windows (PostgreSQL 16 + `FerreteriaVM`), soporta PCs con 4–8 GB RAM, sobrevive cortes de luz sin intervención humana y permite actualizar toda la app (backend + frontend + SQL) reemplazando un único `.jar`.

2. **Resolución *same-origin* en `frontend/src/services/api.ts`:**
   - *Decisión:* En `getApiBaseUrl()`:
     1. Si `VITE_API_URL` está definido (incluso `""`), usar ese valor.
     2. En caso contrario, si `import.meta.env.PROD` y `typeof window !== "undefined"`, devolver `""` (mismo origen relativo `/api/...`).
     3. En desarrollo (`vite dev`) y tests (`vitest`), conservar `"http://localhost:8080"`.
   - *Beneficio:* Cero impacto en desarrollo ni en los 36 tests existentes de Vitest, y funcionamiento automático tanto en `http://localhost:8080` como en `http://192.168.x.x:8080` o `http://SERVIDOR-VM:8080`.

3. **Enrutamiento SPA y seguridad en Spring Boot (`SecurityConfig` + `SpaFallbackController`):**
   - *Decisión:*
     - Permitir `GET` sin autenticación únicamente para activos estáticos del frontend (`"/", "/index.html", "/assets/**", "/logo-vm.png", "/favicon.ico", "/robots.txt"`) y rutas SPA de cliente (`"/login", "/catalogo", "/pos", "/cobrar", "/inventario", "/importar", "/compras"`).
     - Mantener `/api/**` (excepto `POST /api/auth/login` y `GET /api/health`) 100% protegido por `JwtAuthenticationFilter` + RBAC (`ADMIN`/`OPERATOR`).
     - Agregar `SpaFallbackController` que haga `forward:/index.html` solo para rutas SPA conocidas (y nunca para `/api/**` ni archivos con extensión `.js`/`.css`/`.png`).
     - Fijar `server.address: ${SERVER_ADDRESS:0.0.0.0}` en `application.yml` para escuchar en todas las interfaces LAN.

4. **Estructura estándar Windows (`C:\FerreteriaVM\`) y WinSW:**
   - *Decisión:* Usar un layout limpio y separado entre código, configuración y datos:
     - `C:\FerreteriaVM\app\ferreteria-vm.jar` (único artefacto reemplazable en actualizaciones)
     - `C:\FerreteriaVM\app\FerreteriaVM.exe` + `FerreteriaVM.xml` (wrapper WinSW de servicio Windows, con `<depend>postgresql-x64-16</depend>`, `<startmode>Automatic</startmode>` y rotación automática de logs en `C:\FerreteriaVM\logs\`)
     - `C:\FerreteriaVM\runtime\jre\` (opcional: JRE 21 portable de Eclipse Temurin si el técnico quiere cero dependencia de Java instalado globalmente; `instalar.ps1` usa `runtime\jre\bin\java.exe` si existe o cae a `java` del sistema)
     - `C:\FerreteriaVM\config\ferreteria.env` (variables: `SERVER_PORT`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `APP_JWT_SECRET`, `APP_BCV_URL`, `APP_CORS_ALLOWED_ORIGINS`) — jamás sobrescrito por actualizaciones.
     - `C:\FerreteriaVM\backups\` (respaldos `pg_dump` previos a cada actualización y directorio listo para la futura sincronización cifrada al VPS).
   - *Acceso directo de Escritorio:* `instalar.ps1` y `crear-acceso-lan.ps1` crean `Ferretería V&M.lnk` con `logo-vm.ico` (o `favicon.ico` convertido a `.ico` real) lanzando Microsoft Edge (`msedge.exe --app=http://<host>:8080`, siempre presente en Windows 10/11) con respaldo a Chrome o navegador predeterminado.

5. **Actualizador atómico con rollback (`actualizar.ps1`):**
   - *Decisión:* Flujo estricto:
     1. Validar que el nuevo `.jar` existe y que `C:\FerreteriaVM\config\ferreteria.env` existe.
     2. Ejecutar `pg_dump -Fc` (si `pg_dump.exe` está disponible en PostgreSQL 16) hacia `C:\FerreteriaVM\backups\pre-update-<timestamp>.dump`.
     3. Detener el servicio `FerreteriaVM`.
     4. Copiar `ferreteria-vm.jar` → `ferreteria-vm.jar.bak` y colocar el nuevo JAR.
     5. Iniciar `FerreteriaVM` y sondear `GET http://127.0.0.1:<port>/api/health` durante hasta 45 segundos.
     6. Si no responde `200 OK`: detener el servicio, restaurar `ferreteria-vm.jar.bak`, iniciar nuevamente y reportar error + ruta de logs.

## Risks / Trade-offs

- **[TanStack Start SPA output filename (`_shell.html` vs `index.html`)]** → El script `build-release` verificará el archivo shell generado (`index.html` o `_shell.html`) y lo normalizará a `index.html` al copiarlo a `backend/src/main/resources/static/`, validando su existencia antes de empaquetar el JAR.
- **[Binario WinSW y JRE 21 portable no deben commitearse en Git]** → No se suben binarios pesados al repositorio; `deploy/windows/README` y `docs/instalacion-windows-lan.md` documentan la descarga/ubicación de `WinSW-x64.exe` y Temurin JRE 21 (y `build-release` los copia automáticamente si están en una carpeta local `vendor/` ignorada por Git).
- **[Cambio de IP local del servidor por DHCP]** → Documentado en `docs/instalacion-windows-lan.md` recomendar reserva DHCP en el router del cliente o usar el nombre de red local de la PC Windows (`http://NOMBRE-PC:8080`).

## Migration Plan

- Ninguna migración de base de datos requerida.
- Los entornos de desarrollo actuales (`docker-compose.yml` + `mvn spring-boot:run` + `npm run dev`) siguen funcionando exactamente igual sin cambios obligatorios.
