# Proposal: 13-pruebas-e2e-playwright-reportes

## Why

El proyecto ya cuenta con pruebas unitarias y de integración en backend (12 suites JUnit en `backend/src/test/`) y en frontend (11 suites Vitest en `frontend/src/test/`), pero carece de una batería reproducible de **pruebas funcionales End-to-End (E2E)** en navegador real contra el sistema completo (Frontend SPA + Spring Boot + PostgreSQL) y de una **matriz de casos QA** estructurada que permita validar los 12 slices implementados antes de cada entrega al cliente en Windows.

Adicionalmente, el equipo desea poder aprovechar tanto ejecuciones **deterministas automatizadas** (`@playwright/test`) con generación automática de reportes (HTML interactivo + resumen Markdown/JSON + capturas/traces en fallos) como sesiones exploratorias guiadas por IA con el **MCP de Playwright** (`@playwright/mcp`) apoyadas en un playbook dedicado, sin contaminar la base de datos de producción del cliente.

## What Changes

- **Documentación y Matriz Maestra de Casos de Prueba E2E (`docs/qa/`):**
  - Crear `docs/qa/matriz-pruebas-e2e.md` cubriendo de extremo a extremo los flujos críticos e invariantes de negocio de los slices 01 al 12:
    1. Autenticación, sesiones JWT, RBAC (`ADMIN` vs. `OPERATOR`) y ocultamiento de costos/acciones restringidas.
    2. Tasas de cambio USD/VES (tasa manual, protección de tasa manual del día y recálculo inmediato en catálogo).
    3. Catálogo, buscador de mostrador, códigos manuales/auto `INT-XXXX`, `offer_price_usd`, presentaciones y congruencia estricta de decimales (`Galón` entero vs. `Litro` fraccionable).
    4. Inventario, entradas/salidas/ajustes manuales, kardex, alertas de stock bajo y bloqueo estricto de stock negativo (`quantity_base >= 0`).
    5. Importación masiva desde Excel (`.xlsx`/`.csv`), previsualización, omisión de duplicados, "Precio pendiente" bloqueado en POS y stock inicial auditable.
    6. POS de contado: pago 100% USD (sugerencia `offer_price_usd`), pago en VES, **pagos mixtos** (`sale_payments`), negociación exclusiva de `ADMIN`, comprobante térmico 58 mm, anulación con devolución de stock y Resumen Diario de Caja.
    7. Clientes y Cuentas por Cobrar (CxC): venta a crédito en **moneda única estricta** (100% USD o 100% VES), abonos parciales/totales y bloqueo de mezcla de monedas.
    8. Proveedores, Compras (`DRAFT` → `CONFIRMED` → `CANCELLED`), alta rápida de producto desde `/compras`, entrada automática a inventario y abonos de Cuentas por Pagar (CxP).
    9. Verificación de empaquetado single-JAR / same-origin (`/api/health`, recarga directa en rutas SPA sin 404/401).
  - Crear `docs/qa/guia-playwright-mcp.md` con la configuración exacta del servidor MCP de Playwright (`@playwright/mcp`), reglas de seguridad para no tocar BD de producción, flujo para ejecutar pruebas exploratorias guiadas por la matriz y plantilla de reporte para sesiones MCP.
- **Suite Automatizada E2E Multiplataforma con `@playwright/test` (`e2e/`):**
  - Configurar proyecto Playwright independiente en `e2e/` (`package.json`, `playwright.config.ts`) para no acoplar Chromium ni dependencias E2E al bundle de producción de `frontend/`.
  - Parametrizar `PLAYWRIGHT_BASE_URL` (por defecto `http://localhost:8080`, compatible con `http://<IP-LAN>:8080` en Windows o desarrollo local en Linux/WSL) y credenciales de prueba (`E2E_ADMIN_USER`/`E2E_ADMIN_PASS`, `E2E_OPERATOR_USER`/`E2E_OPERATOR_PASS`).
  - Implementar aislamiento de datos por ejecución (prefijo único por corrida / verificación de BD dedicada de pruebas `ferreteria_vm_e2e` + limpieza/guía de reset) para garantizar ejecuciones repetibles sin corromper datos reales.
  - Implementar las specs E2E organizadas por dominio funcional (`01-auth-rbac.spec.ts` hasta `08-purchases-ap.spec.ts`) reutilizando helpers de login y *fixtures* de Excel `.xlsx` de prueba.
- **Sistema de Reportes de Pruebas (HTML + JSON + Markdown):**
  - Configurar los *reporters* nativos de Playwright (`html` con screenshots/traces en fallos y `json` en `e2e/reports/results.json`) más un generador automático de resumen ejecutable en Markdown (`e2e/reports/reporte-e2e.md`) con fecha, `BASE_URL`, entorno (Linux/Windows), totales (pasadas/fallidas/omitidas), duración y tabla detallada por caso QA.
  - Proveer scripts de ejecución convenientes para **Linux/WSL** (`scripts/run-e2e.sh`) y **Windows PowerShell** (`scripts/run-e2e.ps1`) que validen `/api/health`, corran la suite y muestren la ruta al reporte HTML y Markdown.
  - Actualizar `.gitignore` para excluir artefactos temporales generados por ejecuciones locales (`e2e/node_modules/`, `e2e/test-results/`, `e2e/playwright-report/`, `e2e/reports/`).

## Capabilities

### New Capabilities

- `e2e-qa-automation`: Matriz documental de casos de prueba QA, suite automatizada End-to-End multiplataforma (`@playwright/test`) contra PostgreSQL de pruebas dedicada, guía de operación híbrida con `@playwright/mcp` y generación automática de reportes HTML, JSON y Markdown.

### Modified Capabilities

*(Ninguna — no se alteran reglas de negocio, esquema PostgreSQL ni endpoints de producción; solo se añade infraestructura de verificación E2E y atributos `data-testid` puntuales en frontend únicamente si algún control complejo los requiere).*

## Impact

- **Documentación QA:** `docs/qa/matriz-pruebas-e2e.md`, `docs/qa/guia-playwright-mcp.md`.
- **Suite E2E:** nueva carpeta `e2e/` (`package.json`, `playwright.config.ts`, `tests/*.spec.ts`, `fixtures/`, `scripts/generate-markdown-report.mjs`).
- **Scripts multiplataforma:** `scripts/run-e2e.sh` (Linux/WSL) y `scripts/run-e2e.ps1` (Windows).
- **Configuración repo:** `.gitignore` (ignorar `e2e/node_modules/`, `e2e/playwright-report/`, `e2e/test-results/`, `e2e/reports/`).
- **Frontend (mínimo/opcional):** solo atributos `data-testid` puntuales si algún selector accesible (`getByRole` / `getByLabel`) resultara ambiguo en modales complejos.
- **Fuera de alcance respetado:** No se automatiza la impresión física en la impresora térmica YHD-58C (se valida el diálogo/markup del ticket 58 mm en navegador) ni se ejecutan pruebas destructivas contra una BD de producción sin advertencia/aislamiento.
