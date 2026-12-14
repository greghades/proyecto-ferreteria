# Guía de Instalación y Operación en Windows 10/11 (Red Local LAN)

Esta guía describe cómo instalar, operar y actualizar **Ferretería V&M** en una PC principal Windows 10/11 sin Docker ni Node.js, con acceso desde múltiples equipos de mostrador en la red local (LAN).

---

## 1. Requisitos en la PC Principal (Servidor Local)

1. **Windows 10 / 11 (64 bits)**.
2. **PostgreSQL 16** instalado localmente como servicio de Windows (`postgresql-x64-16`).
3. **Java 21 (JRE/JDK)**:
   - Puedes instalar Eclipse Temurin JRE 21 globalmente, **o** colocar un JRE 21 portable dentro de `dist/FerreteriaVM-Release/runtime/jre/` (en la carpeta `vendor/jre/` antes de ejecutar `build-release`).
4. **WinSW (`WinSW-x64.exe`)**:
   - Descargar `WinSW-x64.exe` (Windows Service Wrapper) y colocarlo como `app\FerreteriaVM.exe` dentro del paquete (o en `vendor/WinSW-x64.exe` antes de compilar el release).

---

## 2. Generar el Paquete Portable de Release (Desarrollador)

En Linux/WSL:
```bash
chmod +x scripts/build-release.sh
./scripts/build-release.sh
```

En Windows PowerShell:
```powershell
.\scripts\build-release.ps1
```

Esto genera la carpeta lista para copiar al cliente en `dist/FerreteriaVM-Release/`:
- `app/ferreteria-vm.jar` (backend Spring Boot + frontend SPA embebido)
- `app/FerreteriaVM.xml` (plantilla de servicio Windows)
- `app/ferreteria-vm.ico` (ícono oficial para acceso directo)
- `config/ferreteria.env.example`
- `instalar.ps1`, `actualizar.ps1`, `desinstalar.ps1`, `crear-acceso-lan.ps1`
- `instalacion-windows-lan.md`

---

## 3. Instalación Inicial en la PC Principal

1. Copia la carpeta `FerreteriaVM-Release` a una ruta temporal (ej. `C:\Temp\FerreteriaVM-Release`) y asegúrate de tener `app\FerreteriaVM.exe` (WinSW).
2. Abre **PowerShell como Administrador** y ejecuta:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   cd C:\Temp\FerreteriaVM-Release
   .\instalar.ps1
   ```
3. El instalador realizará automáticamente:
   - Creación de la estructura `C:\FerreteriaVM\` (`app\`, `config\`, `logs\`, `backups\`).
   - Generación de `C:\FerreteriaVM\config\ferreteria.env` con `APP_JWT_SECRET` único (no sobrescribe si ya existe).
   - Creación de base de datos `ferreteria_vm` y usuario `ferreteria` en PostgreSQL 16 local.
   - Registro e inicio del servicio automático **`FerreteriaVM`** (con recuperación automática tras cortes de luz).
   - Verificación de salud en `http://127.0.0.1:8080/api/health`.
   - Creación de regla en Firewall de Windows para el puerto `8080` **únicamente en perfil de red Privada (LAN)**.
   - Creación del acceso directo **"Ferretería V&M"** en el Escritorio en modo ventana dedicada (`--app=http://localhost:8080`).

> **Recomendación de Red:** Configura una **reserva DHCP** para la PC principal en el router del cliente, o usa el nombre de equipo Windows (ej. `http://CAJA-PRINCIPAL:8080`) para que los equipos secundarios no pierdan la conexión si cambia la IP.

---

## 4. Acceso desde Equipos Secundarios en la Red Local (LAN)

En las demás PCs o laptops de mostrador (no requieren instalar Java ni PostgreSQL):
1. Copia únicamente `crear-acceso-lan.ps1` (y opcionalmente `ferreteria-vm.ico` a `C:\FerreteriaVM\app\ferreteria-vm.ico`).
2. Ejecuta en PowerShell:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   .\crear-acceso-lan.ps1 -ServerHost "192.168.1.50" -Port 8080
   ```
   *(Reemplaza `192.168.1.50` por la IP local o nombre de la PC principal).*

---

## 5. Configuración de Impresora Térmica 58 mm (YHD-58C / YHDAA)

Al imprimir el comprobante interno por primera vez en Microsoft Edge o Google Chrome:
1. Selecciona la impresora **`YHD-58C`** (o `POS-58`).
2. En **Más opciones**:
   - **Tamaño de papel:** `58mm` (o rollo continuo 58 mm).
   - **Márgenes:** `Ninguno`.
   - **Escala:** `100%` / `Predeterminado`.
   - **Encabezados y pies de página:** desmarcado.

---

## 6. Actualización Segura de 1 Paso (Con Rollback Automático)

Para actualizar a una nueva versión del sistema, solo necesitas el nuevo `ferreteria-vm.jar`:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
C:\FerreteriaVM\actualizar.ps1 -NewJarPath "C:\Temp\ferreteria-vm.jar"
```

El script automáticamente:
1. Crea un respaldo preventivo `pg_dump` en `C:\FerreteriaVM\backups\pre-update-<fecha>.dump`.
2. Detiene el servicio `FerreteriaVM`.
3. Respalda el JAR anterior como `ferreteria-vm.jar.bak` y copia el nuevo JAR.
4. Inicia el servicio (Flyway aplica migraciones pendientes automáticamente) y verifica `/api/health`.
5. Si el nuevo JAR falla al arrancar, ejecuta **rollback automático** al `.jar.bak` anterior.

---

## 7. Preparación para Respaldos Remotos al VPS (Siguiente Fase)

La carpeta estándar `C:\FerreteriaVM\backups\` y la instancia nativa PostgreSQL 16 quedan listas para conectar una Tarea Programada de Windows que realice respaldos periódicos cifrados hacia el VPS remoto mediante *push* saliente, sin exponer puertos de la tienda a Internet.
