# Spec Delta: e2e-qa-automation

## Purpose

Define la matriz documental de casos de prueba End-to-End (E2E), la suite automatizada multiplataforma con `@playwright/test` contra una base de datos PostgreSQL de pruebas dedicada, la guía de operación híbrida con el MCP de Playwright (`@playwright/mcp`) y la generación automática de reportes HTML, JSON y Markdown.

## ADDED Requirements

### Requirement: Matriz maestra de casos de prueba E2E y playbook para MCP de Playwright
El proyecto SHALL mantener una documentación QA dedicada (`docs/qa/matriz-pruebas-e2e.md` y `docs/qa/guia-playwright-mcp.md`) que centralice todos los casos de prueba funcionales por módulo e invariantes del MVP, sirviendo como referencia común tanto para la suite automatizada `@playwright/test` como para sesiones exploratorias con el MCP de Playwright.

#### Scenario: Cobertura trazable de todos los módulos e invariantes críticos
- **WHEN** un desarrollador o agente QA consulta `docs/qa/matriz-pruebas-e2e.md`
- **THEN** encuentra casos identificados con ID único (ej. `E2E-AUTH-01`, `E2E-POS-03`, `E2E-CXC-02`) organizados por módulo (Auth/RBAC, Tasas, Catálogo y Decimales, Inventario/Kardex, Importación Excel, POS Contado/Mixto/Ticket 58 mm, Clientes/CxC, Compras/CxP y Same-Origin SPA), especificando precondiciones, rol (`ADMIN`/`OPERATOR`), pasos y resultado esperado

#### Scenario: Operación segura con MCP de Playwright mediante guía dedicada
- **WHEN** un usuario configura y ejecuta pruebas exploratorias con `@playwright/mcp` siguiendo `docs/qa/guia-playwright-mcp.md`
- **THEN** la guía provee el bloque de configuración MCP exacto, instrucciones para apuntar exclusivamente a la instancia/BD de pruebas (nunca producción), el prompt estructurado para recorrer la matriz y una plantilla estándar para guardar el reporte de hallazgos

### Requirement: Suite E2E multiplataforma parametrizable y aislada de datos reales
El proyecto SHALL incluir una suite automatizada con `@playwright/test` en `e2e/` ejecutable tanto en Linux/WSL como en Windows mediante `PLAYWRIGHT_BASE_URL` configurable, verificando disponibilidad previa de `/api/health` y aislando los datos creados en cada corrida.

#### Scenario: Ejecución en Linux/WSL o Windows contra cualquier URL destino
- **WHEN** se ejecuta `scripts/run-e2e.sh` (Linux/WSL) o `scripts/run-e2e.ps1` (Windows) indicando `PLAYWRIGHT_BASE_URL` (por ejemplo `http://localhost:8080` o `http://192.168.0.185:8080`)
- **THEN** el script valida que `GET <BASE_URL>/api/health` responda `200 OK`, ejecuta la suite completa de Playwright en navegador real Chromium y evita que fallen las pruebas por colisiones de nombres/códigos gracias a identificadores únicos por corrida y uso de una base de datos de pruebas dedicada (`ferreteria_vm_e2e`)

#### Scenario: Verificación de invariantes críticas en navegador real
- **WHEN** la suite E2E se ejecuta de principio a fin contra la aplicación
- **THEN** valida en navegador real: (a) separación RBAC entre `ADMIN` y `OPERATOR`; (b) bloqueo de stock negativo y registro en kardex; (c) importación Excel omitiendo duplicados y bloqueando venta de productos con "Precio pendiente"; (d) venta POS 100% USD con oferta divisas, venta con pagos mixtos USD+VES y vista previa del comprobante térmico 58 mm; (e) venta a crédito en moneda única con abono en la misma moneda; (f) compra con alta rápida de producto, confirmación con entrada de stock y abono CxP; y (g) recarga directa de rutas SPA (`/pos`, `/catalogo`, `/compras`) sin errores 404/401

### Requirement: Generación automática de reportes de pruebas (HTML, JSON y Markdown)
Cada ejecución de la suite `@playwright/test` SHALL producir automáticamente un reporte HTML interactivo con capturas y trazas de fallos, un archivo de resultados estructurado en JSON y un resumen legible en Markdown listo para entregar o archivar como evidencia QA.

#### Scenario: Generación de reportes al finalizar una corrida E2E
- **WHEN** finaliza la ejecución de la suite E2E (hayan pasado o fallado pruebas)
- **THEN** se generan `e2e/playwright-report/index.html` (con capturas de pantalla y traces en pruebas fallidas), `e2e/reports/results.json` y `e2e/reports/reporte-e2e.md` incluyendo fecha/hora, sistema operativo, `BASE_URL` probada, conteo de pruebas aprobadas/fallidas/omitidas, duración total y tabla con el estado de cada caso de prueba
