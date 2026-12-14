# Spec Delta: local-packaging-deployment

## Purpose

Define el empaquetado portable single-JAR (frontend SPA embebido en Spring Boot con comunicación *same-origin* en red local), la instalación nativa en Windows 10/11 como servicio automático sin Docker, el acceso directo modo aplicación en escritorio y el procedimiento seguro de actualización con rollback.

## ADDED Requirements

### Requirement: Frontend embebido en Spring Boot y acceso same-origin en red local
El sistema SHALL servir la aplicación web compilada (activos estáticos y rutas SPA) directamente desde el mismo servidor Spring Boot (`0.0.0.0:${SERVER_PORT:8080}`), usando rutas relativas (`/api/...`) en compilaciones de producción cuando no se configure `VITE_API_URL`, sin debilitar la seguridad JWT/RBAC de `/api/**`.

#### Scenario: Acceso a rutas SPA y activos estáticos sin autenticación previa
- **WHEN** un navegador en la PC principal (`http://localhost:8080`) o en otro equipo de la red local (`http://<IP-SERVIDOR>:8080`) solicita `/`, `/login`, `/catalogo`, `/pos`, `/logo-vm.png` o archivos en `/assets/**`
- **THEN** Spring Boot responde `200 OK` sirviendo el archivo estático o el documento shell del SPA sin redirigir a error 401 ni requerir Node.js en ejecución

#### Scenario: Endpoints de API mantienen protección JWT y responden same-origin en LAN
- **WHEN** la aplicación cargada desde `http://<IP-SERVIDOR>:8080` realiza peticiones a `/api/auth/login` o `/api/products`
- **THEN** el cliente envía las peticiones al mismo origen (`http://<IP-SERVIDOR>:8080/api/...`) sin hardcodear `localhost:8080`, y el backend sigue exigiendo token JWT válido (`401 Unauthorized` si falta) y control de rol `ADMIN`/`OPERATOR` en `/api/**`

#### Scenario: Ruta inexistente bajo /api devuelve 404/401 de API y no el shell SPA
- **WHEN** un cliente realiza una petición `GET /api/ruta-inexistente`
- **THEN** el backend NO sirve el HTML del SPA y responde con el flujo estándar de seguridad/API (`401` sin token o `404` autenticado)

### Requirement: Generación reproducible de paquete portable de release
El proyecto SHALL incluir scripts automatizados (`scripts/build-release.sh` y `scripts/build-release.ps1`) que compilen el frontend en modo estático standalone, lo empaqueten dentro del JAR ejecutable de Spring Boot y ensamblen una carpeta de distribución lista para instalar en Windows.

#### Scenario: Construcción de release single-JAR en un solo paso
- **WHEN** el desarrollador ejecuta `scripts/build-release.sh` (en Linux/WSL) o `scripts/build-release.ps1` (en Windows)
- **THEN** el script compila el frontend SPA, copia los artefactos estáticos al empaquetado de Spring Boot, genera el único archivo `ferreteria-vm.jar` y ensambla `dist/FerreteriaVM-Release/` incluyendo los scripts de instalación, actualización y plantilla de servicio Windows

### Requirement: Instalación nativa en Windows 10/11 sin Docker con servicio automático y acceso directo
El sistema SHALL proveer scripts y configuración nativa para Windows (`deploy/windows/instalar.ps1`, `FerreteriaVM.xml`, `crear-acceso-lan.ps1`) que instalen la aplicación en `C:\FerreteriaVM\` usando PostgreSQL 16 local, arranque automático como servicio de Windows, apertura de firewall limitada a red privada y acceso directo tipo app en el escritorio.

#### Scenario: Instalación inicial en la PC principal Windows del cliente
- **WHEN** el técnico ejecuta `instalar.ps1` como Administrador en una PC Windows 10/11 con PostgreSQL 16 local
- **THEN** el instalador crea la estructura `C:\FerreteriaVM\` (`app`, `config`, `logs`, `backups`), genera `config\ferreteria.env` con `APP_JWT_SECRET` único sin sobrescribir configuraciones existentes, registra e inicia el servicio automático `FerreteriaVM`, verifica `GET /api/health`, habilita el puerto en Firewall solo para red Privada y crea el acceso directo **"Ferretería V&M"** en el Escritorio en modo ventana de aplicación

#### Scenario: Acceso sin comandos desde equipos secundarios en la red local
- **WHEN** el técnico ejecuta `crear-acceso-lan.ps1` en una PC secundaria de mostrador indicando la IP o nombre de equipo del servidor local
- **THEN** se crea en el Escritorio un acceso directo **"Ferretería V&M"** con el ícono de la marca apuntando a `http://<IP-SERVIDOR>:8080` en modo ventana de aplicación, sin instalar Java ni PostgreSQL en el equipo secundario

### Requirement: Actualización segura de un solo archivo con respaldo preventivo y rollback automático
El sistema SHALL proveer un script de actualización (`deploy/windows/actualizar.ps1`) que permita desplegar una nueva versión reemplazando únicamente `ferreteria-vm.jar`, conservando datos y configuración del cliente intactos, creando un respaldo local previo y revirtiendo automáticamente si el servicio no supera la verificación de salud.

#### Scenario: Actualización exitosa preservando configuración y aplicando migraciones Flyway
- **WHEN** el técnico ejecuta `actualizar.ps1` con un nuevo `ferreteria-vm.jar`
- **THEN** el script genera un respaldo `pg_dump` en `C:\FerreteriaVM\backups\`, detiene `FerreteriaVM`, guarda `ferreteria-vm.jar.bak`, copia el nuevo JAR, inicia el servicio (aplicando migraciones Flyway pendientes), confirma respuesta `200 OK` en `/api/health` y mantiene intacto `C:\FerreteriaVM\config\ferreteria.env`

#### Scenario: Rollback automático si el nuevo JAR falla la verificación de salud
- **WHEN** tras reemplazar `ferreteria-vm.jar` el servicio no responde `200 OK` en `/api/health` dentro del tiempo de espera
- **THEN** `actualizar.ps1` detiene el servicio, restaura `ferreteria-vm.jar.bak`, reinicia el servicio anterior e informa del fallo sin dejar al cliente sin operación
