# Tareas de Implementación: 12-portabilidad-instalador-windows-lan

> Orden según `AGENTS.md`: **Backend + Tests → Frontend + Tests → Scripts de Release, Instalador Windows y Documentación** (sin migración Flyway nueva).

## 1. Backend: Servicio de SPA Embebido, Binding LAN y Tests de Seguridad

- [x] 1.1 Actualizar `backend/src/main/resources/application.yml` (añadir `server.address: ${SERVER_ADDRESS:0.0.0.0}`) y `.gitignore` (ignorar `backend/src/main/resources/static/`, `dist/` y `vendor/` para no versionar bundles compilados ni binarios WinSW/JRE).
- [x] 1.2 Actualizar `SecurityConfig.java` para permitir `GET` sin autenticación únicamente a activos estáticos (`/`, `/index.html`, `/assets/**`, `/logo-vm.png`, `/favicon.ico`, `/robots.txt`) y rutas SPA de cliente (`/login`, `/catalogo`, `/pos`, `/cobrar`, `/inventario`, `/importar`, `/compras`), manteniendo `/api/**` estrictamente protegido por JWT + RBAC; crear `SpaFallbackController.java` que reenvíe las rutas SPA a `/index.html` sin interceptar `/api/**`.
- [x] 1.3 Crear `backend/src/test/java/com/ferreteriavm/api/SpaRoutingSecurityIntegrationTest.java` verificando que: (a) `GET /api/products` sin token sigue devolviendo `401 Unauthorized` y `GET /api/ruta-inexistente` no sirve HTML del SPA; (b) `GET /api/health` responde `200 OK`; (c) las rutas SPA y activos estáticos no son bloqueados con `401`/`403`; ejecutar `cd backend && mvn test` y confirmar todos los tests en verde.

## 2. Frontend: Resolución Same-Origin en Producción y Build Standalone SPA

- [x] 2.1 Actualizar `getApiBaseUrl()` en `frontend/src/services/api.ts` para usar mismo origen (`""`) en builds de producción cuando `VITE_API_URL` no esté definida, conservando `http://localhost:8080` en desarrollo y tests; agregar test unitario en `frontend/src/test/auth-session.test.tsx` (o dedicado) validando el comportamiento.
- [x] 2.2 Configurar modo de compilación estática standalone en `frontend/vite.config.ts` y agregar script `build:standalone` en `frontend/package.json` (generando el shell HTML estático y activos sin requerir servidor Node/Cloudflare en runtime); verificar que `cd frontend && npx tsc --noEmit && npm test -- --run && npm run build && npm run build:standalone` finalizan sin errores y producen los activos estáticos esperados.

## 3. Empaquetado Single-JAR, Instalador Windows LAN, Actualizador Seguro y Guía

- [x] 3.1 Crear `scripts/build-release.sh` (Linux/WSL) y `scripts/build-release.ps1` (Windows) que ejecuten `npm run build:standalone`, copien el SPA compilado normalizado (`index.html` + `assets/` + `logo-vm.png` + `favicon.ico`) en `backend/src/main/resources/static/`, construyan el único JAR ejecutable (`mvn -DskipTests package`), y ensamblen `dist/FerreteriaVM-Release/` con `ferreteria-vm.jar`, scripts de despliegue y plantillas; verificar ejecutando `scripts/build-release.sh` y comprobando que el JAR contiene `BOOT-INF/classes/static/index.html`.
- [x] 3.2 Crear los archivos de despliegue Windows nativo en `deploy/windows/`: `ferreteria.env.example`, `FerreteriaVM.xml` (plantilla WinSW con carga de variables de entorno, dependencia `postgresql-x64-16`, arranque automático y rotación de logs), `instalar.ps1` (creación de `C:\FerreteriaVM\`, generación segura de `APP_JWT_SECRET`, setup opcional de BD PostgreSQL, registro e inicio de servicio, regla de Firewall solo red Privada, verificación `/api/health` y creación del acceso directo de escritorio **"Ferretería V&M"** modo `--app=`), `crear-acceso-lan.ps1` (acceso directo en equipos secundarios LAN), `actualizar.ps1` (respaldo `pg_dump` preventivo, backup `.jar.bak`, reemplazo de JAR, verificación `/api/health` y rollback automático) y `desinstalar.ps1`.
- [x] 3.3 Redactar `docs/instalacion-windows-lan.md` documentando requisitos (PostgreSQL 16 + JRE 21 o portable + WinSW), instalación paso a paso en la PC principal, alta de accesos directos en equipos secundarios de la red local, configuración de la impresora térmica YHD-58C 58 mm, procedimiento de actualización con `actualizar.ps1` y preparación de `C:\FerreteriaVM\backups\` para el futuro respaldo automático al VPS; validar sintaxis y ejecución end-to-end del JAR empaquetado sirviendo frontend + `/api/health`.

## Workflow follow-up

- Al concluir y verificar el empaquetado single-JAR, pruebas de backend (`mvn test`) y pruebas/builds de frontend en la fase `apply`, archivar el cambio `12-portabilidad-instalador-windows-lan`, sincronizar `openspec/specs/` y registrarlo en `docs/mvp-backlog.md`.
