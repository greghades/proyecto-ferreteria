#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
E2E_DIR="$ROOT_DIR/e2e"
BASE_URL="${PLAYWRIGHT_BASE_URL:-http://localhost:8080}"

echo "=== [1/3] Verificando disponibilidad en ${BASE_URL}/api/health ==="
if ! curl -fsS --max-time 5 "${BASE_URL}/api/health" >/dev/null; then
  echo "ERROR: La aplicación no respondió 200 OK en ${BASE_URL}/api/health." >&2
  echo "Levanta el servidor apuntando a la BD de pruebas (ferreteria_vm_e2e) y vuelve a intentar." >&2
  exit 1
fi
echo "OK: ${BASE_URL}/api/health respondió 200."

if [ ! -d "$E2E_DIR/node_modules" ]; then
  echo "ERROR: Falta instalar dependencias en e2e/. Ejecuta:" >&2
  echo "  cd e2e && npm install && npx playwright install chromium" >&2
  exit 1
fi

echo "=== [2/3] Ejecutando suite E2E Playwright contra ${BASE_URL} ==="
cd "$E2E_DIR"
set +e
PLAYWRIGHT_BASE_URL="$BASE_URL" npx playwright test "$@"
TEST_EXIT=$?
set -e

echo "=== [3/3] Generando reporte Markdown ==="
if [ -f "$E2E_DIR/reports/results.json" ]; then
  PLAYWRIGHT_BASE_URL="$BASE_URL" node "$E2E_DIR/scripts/generate-markdown-report.mjs"
fi

echo ""
echo "Reportes generados:"
echo "  - HTML:     $E2E_DIR/playwright-report/index.html (ver con: cd e2e && npm run report)"
echo "  - Markdown: $E2E_DIR/reports/reporte-e2e.md"
echo "  - JSON:     $E2E_DIR/reports/results.json"

exit $TEST_EXIT
