# Design: 13-pruebas-e2e-playwright-reportes

## 1. Arquitectura de Pruebas Híbrida (`@playwright/test` + `@playwright/mcp`)

Para cubrir las pruebas funcionales End-to-End sin ralentizar el build del frontend ni depender exclusivamente de corridas manuales con LLM, se separan dos capas complementarias sobre una única fuente de verdad (`docs/qa/matriz-pruebas-e2e.md`):

```
docs/qa/matriz-pruebas-e2e.md  (Contrato maestro de casos QA E2E-*)
       │
       ├──► e2e/ (@playwright/test — determinista, 1 comando)
       │      ├── playwright.config.ts  (BASE_URL, reporters html + json, trace/screenshot on failure)
       │      ├── tests/01..08-*.spec.ts
       │      ├── fixtures/             (plantilla .xlsx de prueba)
       │      └── scripts/generate-markdown-report.mjs  ──► e2e/reports/reporte-e2e.md
       │
       └──► docs/qa/guia-playwright-mcp.md  (Sesiones exploratorias con @playwright/mcp)
```

### Por qué separar `e2e/` de `frontend/`
- `frontend/package.json` se mantiene ligero (solo dependencias de UI y Vitest) y no descarga binarios de Chromium en cada `npm install` de build de producción.
- `e2e/` tiene su propio `package.json`, `playwright.config.ts` y scripts, instalando únicamente Chromium (`npx playwright install chromium`) tanto en Linux/WSL como en Windows.

## 2. Estrategia Multiplataforma (Linux/WSL y Windows) y Aislamiento de BD

1. **URL configurable (`PLAYWRIGHT_BASE_URL`):**
   - Por defecto `http://localhost:8080` (Single-JAR Spring Boot sirviendo SPA embebido) o cualquier URL (`http://localhost:5173` en dev o `http://<IP-SERVIDOR>:8080` en LAN Windows).
   - Los scripts `scripts/run-e2e.sh` (Linux/WSL) y `scripts/run-e2e.ps1` (Windows) verifican primero `GET ${PLAYWRIGHT_BASE_URL}/api/health` (`200 OK`) antes de lanzar Playwright para fallar rápido con un mensaje claro si el servidor no está levantado.
2. **Aislamiento de base de datos (`ferreteria_vm_e2e`):**
   - Las pruebas E2E escriben datos reales (productos, compras, ventas, clientes, abonos).
   - Se documenta y soporta levantar el backend contra una base de datos PostgreSQL dedicada (`ferreteria_vm_e2e`) usando el mismo JAR/servicio con `DB_URL=jdbc:postgresql://localhost:<puerto>/ferreteria_vm_e2e` (Flyway crea el esquema y usuarios semilla `admin` / `operador` automáticamente).
   - Adicionalmente, cada corrida genera un sufijo único (`RUN_ID`, ej. timestamp corto) para códigos de producto, nombres de clientes/proveedores y referencias, permitiendo re-ejecutar la suite sin colisiones incluso si la BD de pruebas no se recreó entre corridas.
   - Ejecución secuencial controlada (`workers: 1` por defecto en `playwright.config.ts`) para evitar condiciones de carrera sobre tasas de cambio globales o stock compartido durante una misma corrida.

## 3. Estrategia de Selectores y Estabilidad

- Priorizar selectores semánticos/accesibles de Playwright (`getByRole`, `getByLabel`, `getByPlaceholder`, `getByText`).
- Solo si algún control complejo (p. ej. tabla de pagos mixtos en POS o modal de alta rápida en Compras) resulta ambiguo, se añadirán atributos `data-testid` mínimos en `frontend/src/` sin cambiar estilos ni lógica.
- Almacenar credenciales de prueba en variables de entorno con defaults alineados al seed de Flyway (`admin` / `Admin123*`, `operador` / `Operador123*`), permitiendo sobreescribirlas si el entorno de pruebas usa otras claves.

## 4. Pipeline de Reportes (HTML + JSON + Markdown)

En `e2e/playwright.config.ts`:
- `reporter`:
  - `['list']` (salida clara en consola Linux/Windows).
  - `['html', { outputFolder: 'playwright-report', open: 'never' }]` (evidencia visual interactiva).
  - `['json', { outputFile: 'reports/results.json' }]` (datos estructurados).
- `use`:
  - `screenshot: 'only-on-failure'`
  - `trace: 'retain-on-failure'`
  - `video: 'retain-on-failure'`
- Post-proceso (`e2e/scripts/generate-markdown-report.mjs`):
  - Lee `e2e/reports/results.json` (siempre se ejecuta al final, incluso si algún test falló) y genera `e2e/reports/reporte-e2e.md` con:
    - Metadatos de corrida (fecha/hora, SO, `BASE_URL`, navegador).
    - Resumen cuantitativo (Total, Pasadas, Fallidas, Omitidas, Duración).
    - Tabla detallada por archivo/caso QA (`ID`, `Caso`, `Estado`, `Duración`, `Error resumido` si aplica).
    - Enlace/ruta al reporte HTML (`e2e/playwright-report/index.html`).

## 5. Configuración del MCP de Playwright (`@playwright/mcp`)

En `docs/qa/guia-playwright-mcp.md` se documentará:
- Configuración JSON estándar para registrar `@playwright/mcp` en clientes compatibles (ej. `npx -y @playwright/mcp@latest`).
- Flujo recomendado:
  1. Confirmar que el backend apunta a `ferreteria_vm_e2e` (nunca a producción del cliente).
  2. Indicar al agente leer `docs/qa/matriz-pruebas-e2e.md` y ejecutar los bloques deseados (o depurar un caso que falló en `@playwright/test`).
  3. Guardar el reporte exploratorio en `e2e/reports/reporte-mcp-<fecha>.md` usando la plantilla incluida.
