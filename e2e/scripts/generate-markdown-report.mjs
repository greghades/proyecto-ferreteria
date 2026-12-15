#!/usr/bin/env node
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const e2eRoot = path.resolve(__dirname, "..");
const resultsPath = path.join(e2eRoot, "reports", "results.json");
const outputPath = path.join(e2eRoot, "reports", "reporte-e2e.md");

if (!fs.existsSync(resultsPath)) {
  console.error(`No se encontró ${resultsPath}. Ejecuta primero la suite Playwright.`);
  process.exit(1);
}

const raw = JSON.parse(fs.readFileSync(resultsPath, "utf-8"));
const baseUrl = process.env.PLAYWRIGHT_BASE_URL || raw.config?.projects?.[0]?.use?.baseURL || "http://localhost:8080";
const runDate = new Date().toISOString();
const platform = `${os.type()} ${os.release()} (${os.arch()})`;

const rows = [];
let passed = 0;
let failed = 0;
let skipped = 0;
let totalDurationMs = 0;

function collectSuites(suites, parentTitle = "") {
  for (const suite of suites || []) {
    const suiteName = parentTitle ? `${parentTitle} > ${suite.title}` : suite.title;
    for (const spec of suite.specs || []) {
      for (const test of spec.tests || []) {
        const lastResult = test.results?.[test.results.length - 1];
        const status = lastResult?.status || test.status || "unknown";
        const duration = lastResult?.duration || 0;
        totalDurationMs += duration;

        let icon = "⚠️";
        if (status === "passed" || status === "expected") {
          passed++;
          icon = "✅ Pasada";
        } else if (status === "skipped") {
          skipped++;
          icon = "⏭️ Omitida";
        } else {
          failed++;
          icon = "❌ Fallida";
        }

        const errorMsg = (lastResult?.errors || [])
          .map((e) => (e.message || "").replace(/\r?\n/g, " ").trim())
          .filter(Boolean)
          .join(" | ")
          .slice(0, 180);

        rows.push({
          file: suite.file || "",
          title: `${suiteName ? `${suiteName} — ` : ""}${spec.title}`,
          status: icon,
          duration: `${(duration / 1000).toFixed(2)}s`,
          error: errorMsg || "—",
        });
      }
    }
    collectSuites(suite.suites, suiteName);
  }
}

collectSuites(raw.suites);

const total = passed + failed + skipped;
const overall = failed === 0 && total > 0 ? "✅ TODAS LAS PRUEBAS APROBADAS" : "❌ CON FALLOS / INCOMPLETO";

const lines = [
  "# Reporte de Pruebas E2E — Ferretería V&M",
  "",
  `- **Estado general:** ${overall}`,
  `- **Fecha (ISO):** ${runDate}`,
  `- **URL probada:** \`${baseUrl}\``,
  `- **Entorno / SO:** ${platform}`,
  `- **Duración total:** ${(totalDurationMs / 1000).toFixed(2)}s`,
  `- **Reporte HTML interactivo:** \`e2e/playwright-report/index.html\` (abrir con \`cd e2e && npm run report\`)`,
  "",
  "## Resumen Cuantitativo",
  "",
  "| Total | Aprobadas | Fallidas | Omitidas |",
  "| :---: | :---: | :---: | :---: |",
  `| **${total}** | ${passed} | ${failed} | ${skipped} |`,
  "",
  "## Detalle por Caso de Prueba",
  "",
  "| Caso / Escenario | Estado | Duración | Observación / Error |",
  "| :--- | :---: | :---: | :--- |",
  ...rows.map(
    (r) =>
      `| ${r.title.replace(/\|/g, "\\|")} | ${r.status} | ${r.duration} | ${r.error.replace(/\|/g, "\\|")} |`,
  ),
  "",
];

fs.mkdirSync(path.dirname(outputPath), { recursive: true });
fs.writeFileSync(outputPath, lines.join("\n"), "utf-8");
console.log(`Reporte Markdown generado en: ${outputPath}`);
