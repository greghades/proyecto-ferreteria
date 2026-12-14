# Tareas de Implementación: 11-ticket-termico-58mm

> Sin migración Flyway ni cambios de backend (impresión térmica 58 mm 100% desde el navegador, respetando `docs/context/01-reglas-negocio.md`).

## 1. Motor de Impresión Térmica 58 mm y Vista Previa en Modal

- [x] 1.1 Crear `frontend/src/lib/print-receipt.ts` con `buildThermalReceipt58mmHtml(sale)` (HTML autónomo con `@page { size: 58mm auto; margin: 0; }`, ancho de rollo `58mm` / área útil `48mm`, tipografía monoespaciada monocromática de alto contraste, logo `/logo-vm.png` en escala de grises, ítems en 2 líneas compactas, totales USD/Bs., desglose de pagos, vuelto, nota de crédito/anulación, margen inferior de avance `6mm` y escapado HTML seguro) y `printThermalReceipt58mm(sale)` (impresión mediante `<iframe>` oculto con espera segura de imagen y limpieza automática, eliminando las 2 páginas PDF en blanco).
- [x] 1.2 Actualizar `frontend/src/components/app/SaleReceiptDialog.tsx` para usar `printThermalReceipt58mm(sale)` en el botón **Imprimir** y adaptar la vista previa del modal al formato fiel de ticket térmico **58 mm** (columna compacta centrada, ítems en 2 líneas, metadatos compactos e indicación `Formato térmico 58 mm`); actualizar también `@media print` en `frontend/src/styles.css` a `@page { size: 58mm auto; margin: 0; }` y `58mm`.
- [x] 1.3 Crear `frontend/src/test/receipt-print.test.tsx` (y verificar `frontend/src/test/pos.test.tsx`) cubriendo: generación del HTML térmico 58 mm (`@page { size: 58mm auto; margin: 0; }`, ítems en 2 líneas, escapado HTML, venta de contado/mixta con vuelto, venta a crédito y venta anulada) e invocación del `<iframe>` de impresión al pulsar **Imprimir** en `SaleReceiptDialog`; ejecutar `cd frontend && npx tsc --noEmit && npm test -- --run && npm run build` sin errores.

## Workflow follow-up

- Al concluir y verificar las pruebas y build de frontend en la fase `apply`, archivar el cambio `11-ticket-termico-58mm` con OpenSpec, sincronizar `openspec/specs/` y registrar el slice en `docs/mvp-backlog.md`.
