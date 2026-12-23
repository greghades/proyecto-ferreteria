# Tareas de Implementación: 13-pruebas-e2e-playwright-reportes

> Orden de ejecución: **Documentación QA y Playbook MCP → Infraestructura Playwright + Reportes → Specs E2E por módulo → Scripts Multiplataforma y Verificación** (sin cambios de esquema SQL ni reglas de negocio).

## 1. Documentación QA y Guía de MCP de Playwright

- [x] 1.1 Crear `docs/qa/matriz-pruebas-e2e.md` consolidando los casos de prueba funcionales con ID único (`E2E-AUTH-*`, `E2E-RATE-*`, `E2E-CAT-*`, `E2E-INV-*`, `E2E-IMP-*`, `E2E-POS-*`, `E2E-CXC-*`, `E2E-COMP-*`, `E2E-SPA-*`), roles (`ADMIN`/`OPERATOR`), precondiciones, pasos y criterios de aceptación alineados con `openspec/specs/` y `docs/context/01-reglas-negocio.md`.
- [x] 1.2 Crear `docs/qa/guia-playwright-mcp.md` documentando la configuración de `@playwright/mcp`, el aislamiento obligatorio con BD de pruebas (`ferreteria_vm_e2e`), cómo correr pruebas exploratorias guiadas por la matriz en Linux/WSL y Windows, y la plantilla estándar de reporte MCP.

## 2. Proyecto Playwright Independiente y Generador de Reportes

- [x] 2.1 Crear `e2e/package.json` y `e2e/playwright.config.ts` configurando `@playwright/test`, `PLAYWRIGHT_BASE_URL` (default `http://localhost:8080`), ejecución controlada (`workers: 1`), `screenshot: 'only-on-failure'`, `trace: 'retain-on-failure'`, y *reporters* `list`, `html` (`e2e/playwright-report`) y `json` (`e2e/reports/results.json`).
- [x] 2.2 Crear `e2e/scripts/generate-markdown-report.mjs` que transforme `e2e/reports/results.json` en `e2e/reports/reporte-e2e.md` con metadatos de entorno (SO, fecha, `BASE_URL`), resumen de totales y tabla de resultados por caso QA; actualizar `.gitignore` para excluir `e2e/node_modules/`, `e2e/playwright-report/`, `e2e/test-results/` y `e2e/reports/`.
- [x] 2.3 Crear helpers reutilizables en `e2e/helpers/` (`auth.ts` para login `ADMIN`/`OPERATOR`, `run-id.ts` para prefijos únicos por corrida, `health.ts` para pre-chequeo `/api/health`) y el fixture de Excel en `e2e/fixtures/` (generador o archivo `.xlsx` con productos válidos, duplicados y "Precio pendiente").

## 3. Batería de Pruebas E2E Automatizadas (`e2e/tests/`)

- [x] 3.1 Implementar `e2e/tests/01-auth-rbac-spa.spec.ts`: login/logout `ADMIN` y `OPERATOR`, verificación de rutas/botones restringidos para `OPERATOR` (sin costos ni acceso a compras/importación/tasas manuales) y recarga directa en rutas SPA (`/catalogo`, `/pos`, `/inventario`) sin 404/401.
- [x] 3.2 Implementar `e2e/tests/02-tasas-catalogo-decimales.spec.ts`: actualización de tasa manual (`ADMIN`), alta de producto con código manual y autogenerado `INT-XXXX`, configuración de `offer_price_usd`, búsqueda en mostrador y validación estricta de decimales (`Galón` entero vs. `Litro` fraccionable).
- [x] 3.3 Implementar `e2e/tests/03-inventario-importacion.spec.ts`: entradas/salidas/ajustes manuales, verificación de kardex, bloqueo estricto de stock negativo, importación masiva `.xlsx` con previsualización, omisión de duplicados y validación de "Precio pendiente" bloqueado en POS.
- [x] 3.4 Implementar `e2e/tests/04-pos-contado-mixto-ticket.spec.ts`: venta de contado 100% USD con sugerencia `offer_price_usd`, venta con **pagos mixtos** (USD + VES) a precio regular, verificación del diálogo/vista previa del ticket térmico 58 mm, anulación con motivo (`ADMIN`) devolviendo stock y verificación del Resumen Diario de Caja.
- [x] 3.5 Implementar `e2e/tests/05-clientes-cxc.spec.ts`: alta de cliente, venta a crédito en moneda única estricta (USD y VES), registro de abono parcial/total en la misma moneda y verificación de reducción de saldo pendiente.
- [x] 3.6 Implementar `e2e/tests/06-compras-cxp.spec.ts`: alta de proveedor, borrador de compra (`DRAFT`), alta rápida de producto no registrado directamente desde `/compras`, confirmación (`CONFIRMED`) verificando entrada a inventario, y registro de abono en Cuentas por Pagar (CxP).
- [x] 3.7 Añadir únicamente los `data-testid` estrictamente necesarios en `frontend/src/` si algún control complejo de los flujos anteriores requiere selector inequívoco, verificando que `cd frontend && npm test && npm run build` sigan en verde.

## 4. Scripts Multiplataforma y Verificación Final

- [x] 4.1 Crear `scripts/run-e2e.sh` (Linux/WSL) y `scripts/run-e2e.ps1` (Windows PowerShell) que validen `/api/health`, ejecuten `npx playwright test`, generen `e2e/reports/reporte-e2e.md` incluso si hay fallos y muestren las rutas al reporte HTML y Markdown.
- [ ] 4.2 Ejecutar la verificación completa de la suite contra una instancia local con BD `ferreteria_vm_e2e` (confirmando la generación de `e2e/playwright-report/index.html`, `e2e/reports/results.json` y `e2e/reports/reporte-e2e.md`), revisar que `frontend` (`npm test && npm run build`) siga en verde y preparar el archivado OpenSpec.

## Workflow follow-up

- Tras completar y verificar todas las tareas en `apply`, archivar `13-pruebas-e2e-playwright-reportes`, sincronizar `openspec/specs/e2e-qa-automation/spec.md` y registrarlo como `Completado` en `docs/mvp-backlog.md`.
