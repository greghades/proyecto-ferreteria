# Guía de Pruebas E2E con Playwright y MCP (`@playwright/mcp`)

Esta guía explica cómo configurar y ejecutar las pruebas End-to-End de **Ferretería V&M** en **Linux/WSL** y **Windows**, combinando:
- **Suite automatizada (`@playwright/test` en `e2e/`):** ejecuciones repetibles en 1 comando con reporte HTML interactivo, JSON y Markdown.
- **MCP de Playwright (`@playwright/mcp`):** pruebas exploratorias guiadas por IA, validación visual o depuración interactiva usando la matriz [`docs/qa/matriz-pruebas-e2e.md`](./matriz-pruebas-e2e.md).

---

## 1. Regla de Oro: Aislamiento de Base de Datos (`ferreteria_vm_e2e`)

Las pruebas E2E crean productos, compras, ventas, clientes, anulaciones y abonos reales en PostgreSQL. **Nunca apuntes las pruebas a la base de datos de producción del cliente.**

### Crear la base de datos de pruebas (una sola vez)

En PostgreSQL (ajusta el puerto `5432` o `5433` según tu equipo):

```sql
CREATE DATABASE ferreteria_vm_e2e OWNER ferreteria;
```

### Levantar el backend apuntando a la BD de pruebas

- **En Linux/WSL (desarrollo):**
  ```bash
  DB_URL=jdbc:postgresql://localhost:5432/ferreteria_vm_e2e \
  DB_USER=ferreteria \
  DB_PASSWORD=ferreteria \
  SERVER_PORT=8080 \
  java -jar dist/FerreteriaVM-Release/app/ferreteria-vm.jar
  ```
- **En Windows (validación pre-entrega con el Single-JAR en puerto separado `8081` para no tocar el servicio en `8080`):**
  ```powershell
  $env:SERVER_PORT = "8081"
  $env:DB_URL = "jdbc:postgresql://localhost:5433/ferreteria_vm_e2e"
  $env:DB_USER = "ferreteria"
  $env:DB_PASSWORD = "TU_CLAVE_TEST"
  $env:APP_JWT_SECRET = "clave-pruebas-e2e-minimo-32-caracteres-123456"
  java -jar "C:\Temp\FerreteriaVM-Release\app\ferreteria-vm.jar"
  ```
  Flyway aplicará automáticamente todas las migraciones y creará los usuarios `admin` (`Admin123*`) y `operador` (`Operador123*`).

---

## 2. Instalación Inicial de la Suite `@playwright/test`

Requiere **Node.js 20+** instalado (en Linux/WSL o Windows):

```bash
cd e2e
npm install
npx playwright install chromium
```

*(En Linux/WSL, si faltan librerías del sistema para Chromium, ejecuta una sola vez: `npx playwright install-deps chromium`.)*

---

## 3. Ejecutar la Suite Automatizada y Obtener Reportes

### En Linux / WSL
```bash
chmod +x scripts/run-e2e.sh
PLAYWRIGHT_BASE_URL=http://localhost:8080 ./scripts/run-e2e.sh
```

### En Windows (PowerShell)
```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\scripts\run-e2e.ps1 -BaseUrl "http://localhost:8081"
```

También puedes validar acceso en red local (LAN) apuntando a la IP del servidor Windows:
```powershell
.\scripts\run-e2e.ps1 -BaseUrl "http://192.168.0.185:8081"
```

### Reportes generados automáticamente (incluso si falla algún test)
1. **Reporte HTML interactivo (con capturas y traces de fallos):**
   - `e2e/playwright-report/index.html`
   - Abrir con: `cd e2e && npm run report`
2. **Resumen legible en Markdown (listo para entregar o archivar):**
   - `e2e/reports/reporte-e2e.md`
3. **Resultados estructurados en JSON:**
   - `e2e/reports/results.json`

---

## 4. Configuración del MCP de Playwright (`@playwright/mcp`)

El servidor MCP de Playwright permite que el agente de IA controle un navegador Chromium real para ejecutar pruebas exploratorias, inspeccionar el DOM o depurar un fallo detectado por la suite automatizada.

### Registro del servidor MCP

Agrega la siguiente entrada en la configuración de servidores MCP de tu cliente (Antigravity / VS Code / Claude Desktop / Cursor):

```json
{
  "mcpServers": {
    "playwright": {
      "command": "npx",
      "args": [
        "-y",
        "@playwright/mcp@latest"
      ]
    }
  }
}
```

- **En Windows**, si `npx` requiere shell explícito:
  ```json
  {
    "mcpServers": {
      "playwright": {
        "command": "cmd",
        "args": ["/c", "npx", "-y", "@playwright/mcp@latest"]
      }
    }
  }
  ```
- Si deseas ejecutarlo sin ventana visible (headless), agrega `"--headless"` al arreglo `args`.

### Prompt recomendado para correr sesiones QA con MCP

> Lee `docs/qa/matriz-pruebas-e2e.md` y ejecuta los bloques `[indicar bloques, ej. 1 y 4]` usando el MCP de Playwright contra `http://localhost:8081` (instancia de pruebas con BD `ferreteria_vm_e2e`). Usa credenciales `admin` / `Admin123*` y `operador` / `Operador123*`. Al terminar, guarda el reporte en `e2e/reports/reporte-mcp-YYYY-MM-DD.md` siguiendo la plantilla de `docs/qa/guia-playwright-mcp.md`.

---

## 5. Plantilla de Reporte para Sesiones Exploratorias MCP

Guardar en `e2e/reports/reporte-mcp-YYYY-MM-DD.md`:

```markdown
# Reporte de Pruebas Exploratorias E2E (Playwright MCP)

- **Fecha:** YYYY-MM-DD HH:mm
- **Entorno / SO:** Windows 11 / Linux
- **URL probada:** http://localhost:8081
- **Base de datos:** ferreteria_vm_e2e

## Resumen
- **Casos ejecutados:** X
- **Aprobados:** Y
- **Fallidos:** Z

## Detalle por Caso
| ID Caso | Módulo | Resultado | Observaciones / Evidencia |
| :--- | :--- | :---: | :--- |
| `E2E-POS-01` | POS Contado USD | ✅ Aprobado | Oferta divisas aplicada correctamente |
| `E2E-INV-02` | Inventario | ❌ Fallido | Descripción del error y captura adjunta |

## Hallazgos y Acciones Recomendadas
1. ...
```
