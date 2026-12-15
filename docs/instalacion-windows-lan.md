# Guía de Instalación y Operación en Windows 10/11 (Red Local LAN)

Esta guía describe cómo instalar, operar, respaldar y actualizar **Ferretería V&M** en la PC principal del cliente (Windows 10/11, sin Docker ni Node.js), y cómo conectar el resto de equipos de mostrador en la red local (LAN).

> **Método Rápido (Recomendado):** Haz doble clic en **`Asistente-Instalacion.bat`**. Incluye un menú guiado que detecta el puerto de PostgreSQL automáticamente, te pregunta solo lo necesario y permite instalar la PC principal, configurar PCs secundarias, actualizar o sacar respaldos sin escribir comandos.

---

## 1. Requisitos en la PC Principal (Servidor Local)

> **Importante:** El servidor y PostgreSQL se instalan **únicamente en una PC principal**. Los demás equipos y teléfonos solo se conectan a ella por red local.

1. **Windows 10 / 11 (64 bits)**.
2. **PostgreSQL 16** (o 15/17) instalado localmente como servicio de Windows (anota el **puerto** elegido durante la instalación, por defecto `5432` o `5433`, y la contraseña del usuario `postgres`).
3. **Java 21 (JRE/JDK)**:
   - Instala Eclipse Temurin JRE/JDK 21 globalmente (añadiéndolo al `PATH` del sistema), **o** coloca un JRE 21 portable dentro de `FerreteriaVM-Release\runtime\jre\`.
4. **WinSW (`WinSW-x64.exe`)**:
   - Ya debe estar incluido dentro del paquete como `app\FerreteriaVM.exe`.

---

## 2. Instalación Inicial en la PC Principal del Cliente

1. Copia la carpeta `FerreteriaVM-Release` al equipo del cliente (por ejemplo en `C:\Temp\FerreteriaVM-Release`).
2. Abre **PowerShell como Administrador** y ejecuta:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   cd C:\Temp\FerreteriaVM-Release
   .\instalar.ps1 -PgPort 5433
   ```
   *(Cambia `5433` por `5432` si el PostgreSQL del cliente escucha en el puerto `5432`).*

   Si deseas definir un usuario, base de datos o contraseña específicos desde el inicio:
   ```powershell
   .\instalar.ps1 -PgPort 5433 -DbUser "ferreteria_app" -DbName "ferreteria_vm_prod" -DbPassword "CLAVE_SEGURA"
   ```

3. Cuando te lo pida, ingresa la **contraseña del usuario administrador `postgres`** (una sola vez).
4. El instalador realizará automáticamente:
   - Creación de `C:\FerreteriaVM\` (`app\`, `config\`, `logs\`, `backups\`) y copia de scripts operativos (`actualizar.ps1`, `desinstalar.ps1`, `crear-acceso-lan.ps1`).
   - Generación de `C:\FerreteriaVM\config\ferreteria.env` con `APP_JWT_SECRET` único.
   - Creación/habilitación (`WITH LOGIN`) del usuario y base de datos en PostgreSQL con permisos en el esquema `public`.
   - Registro e inicio del servicio automático **`FerreteriaVM`** (dependiente de PostgreSQL y con reinicio automático).
   - Verificación de salud en `http://127.0.0.1:8080/api/health` (`200 OK`).
   - Regla en Firewall de Windows para el puerto `8080` en el perfil de red **Privada (LAN)**.
   - Acceso directo **"Ferretería V&M"** en el Escritorio apuntando a `http://localhost:8080`.

### Verificaciones recomendadas tras instalar en el cliente
* **Red en perfil Privado:** En Windows (*Configuración → Red e Internet → Propiedades*), asegúrate de que la red del local esté marcada como **Privada** (no Pública), para que el Firewall permita conexiones LAN al puerto `8080`.
* **Reserva DHCP en el router (o nombre del equipo):** Configura una IP fija/reserva DHCP para la PC principal en el router del cliente, o usa el nombre de equipo Windows (ej. `CAJA-PRINCIPAL`).
* **Sin suspensión automática:** En *Opciones de energía* de Windows, desactiva la suspensión automática para que el servidor no se desconecte durante la jornada.
* **Sin VPN activa:** Si la PC tiene una VPN instalada (como Proton VPN), desconéctala o habilita *Conexiones LAN*, ya que las VPN suelen bloquear el tráfico local entrante.

---

## 3. Dar Acceso al Resto de Equipos en la Red Local (LAN)

### A. En otras PCs o laptops de mostrador
No requieren instalar Java, PostgreSQL ni la aplicación.
1. Averigua la **IP local** o el **nombre de equipo** de la PC principal (por ejemplo `192.168.0.185` o `DESKTOP-IT3TO69`).
2. Copia a la PC secundaria únicamente `crear-acceso-lan.ps1` y `app\ferreteria-vm.ico` (por ejemplo a `C:\Temp\`).
3. Abre PowerShell en la PC secundaria y ejecuta:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   cd C:\Temp
   .\crear-acceso-lan.ps1 -ServerHost "192.168.0.185" -Port 8080 -IconPath "C:\Temp\ferreteria-vm.ico"
   ```
   *(Puedes reemplazar `"192.168.0.185"` por el nombre del equipo servidor si prefieres no depender de la IP).*

### B. En teléfonos o tablets (Android / iOS)
1. Conecta el teléfono al **mismo Wi-Fi / router** que la PC principal (sin datos móviles ni VPN).
2. Abre Chrome o Safari y entra a:
   ```text
   http://192.168.0.185:8080
   ```
3. *(Opcional)* Usa **"Añadir a pantalla de inicio"** en el navegador para dejarlo como acceso directo tipo app.

---

## 4. ¿Qué pasa al apagar y encender la PC principal?

* El servicio `FerreteriaVM` está registrado con inicio automático diferido (`Automatic (Delayed Start)`), dependencia sobre el servicio de PostgreSQL y recuperación automática en caso de fallo.
* **Al encender la PC:** Windows arranca primero PostgreSQL y luego `FerreteriaVM` automáticamente (~30 a 60 segundos después del arranque), sin tener que abrir consolas ni iniciar nada manualmente.
* Todos los equipos y teléfonos de la red local podrán volver a acceder en cuanto termine de iniciar el servicio.

---

## 5. Cómo Realizar una Actualización

Cuando tengas una nueva versión de `ferreteria-vm.jar`:
1. Copia el nuevo archivo (ej. `C:\Temp\ferreteria-vm.jar`) a la PC principal.
2. Abre **PowerShell como Administrador** y ejecuta:
   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   C:\FerreteriaVM\actualizar.ps1 -NewJarPath "C:\Temp\ferreteria-vm.jar"
   ```
3. El script automáticamente:
   - Lee el puerto de PostgreSQL y el nombre de la BD desde `C:\FerreteriaVM\config\ferreteria.env`.
   - Crea un respaldo preventivo `pg_dump` en `C:\FerreteriaVM\backups\pre-update-<fecha>.dump`.
   - Detiene el servicio `FerreteriaVM`, guarda `ferreteria-vm.jar.bak` y copia el nuevo JAR.
   - Inicia el servicio (Flyway aplica migraciones pendientes) y verifica `/api/health`.
   - Si falla al arrancar, ejecuta **rollback automático** a la versión anterior.

---

## 6. Cómo Generar y Restaurar un Respaldo Manual de la Base de Datos

### Generar respaldo manual (`pg_dump`)
Abre PowerShell en la PC principal y ejecuta (ajustando el puerto `-p`, usuario `-U` y base de datos según `C:\FerreteriaVM\config\ferreteria.env`):

```powershell
$Fecha = Get-Date -Format "yyyyMMdd-HHmmss"
$env:PGPASSWORD = "TU_DB_PASSWORD"
& "C:\Program Files\PostgreSQL\16\bin\pg_dump.exe" -h localhost -p 5433 -U ferreteria_app -Fc -f "C:\FerreteriaVM\backups\manual-$Fecha.dump" ferreteria_vm_prod
Remove-Item Env:PGPASSWORD
```
Guarda periódicamente los archivos `.dump` de `C:\FerreteriaVM\backups\` en un pendrive, disco externo o nube.

### Restaurar un respaldo (`pg_restore`)
En caso de emergencia o migración a otra PC (con la BD destino creada y el servicio `FerreteriaVM` detenido):
```powershell
& "C:\FerreteriaVM\app\FerreteriaVM.exe" stop
$env:PGPASSWORD = "TU_DB_PASSWORD"
& "C:\Program Files\PostgreSQL\16\bin\pg_restore.exe" -h localhost -p 5433 -U ferreteria_app -d ferreteria_vm_prod --clean --if-exists "C:\FerreteriaVM\backups\ARCHIVO.dump"
Remove-Item Env:PGPASSWORD
& "C:\FerreteriaVM\app\FerreteriaVM.exe" start
```

---

## 7. Usuarios del Sistema y Múltiples Operadores

La versión actual incluye dos usuarios iniciales creados por la migración base:
* **`admin`** (contraseña inicial: `Admin123*`, rol `ADMIN`)
* **`operador`** (contraseña inicial: `Operador123*`, rol `OPERATOR`)

Esta versión del sistema no cuenta con pantalla web para crear usuarios adicionales, pero pueden operar múltiples equipos simultáneamente (cada navegador mantiene su propia sesión JWT independiente). Si necesitas crear operadores adicionales (por ejemplo `operador2`, `caja2`), puedes insertarlos directamente en la tabla `users` de PostgreSQL generando un hash BCrypt (`$2a$10$...`) para su contraseña.

---

## 8. Configuración de Impresora Térmica 58 mm (YHD-58C / YHDAA)

Al imprimir el comprobante interno por primera vez en Microsoft Edge o Google Chrome:
1. Selecciona la impresora **`YHD-58C`** (o `POS-58`).
2. En **Más opciones**:
   - **Tamaño de papel:** `58mm` (o rollo continuo 58 mm).
   - **Márgenes:** `Ninguno`.
   - **Escala:** `100%` / `Predeterminado`.
   - **Encabezados y pies de página:** desmarcado.
