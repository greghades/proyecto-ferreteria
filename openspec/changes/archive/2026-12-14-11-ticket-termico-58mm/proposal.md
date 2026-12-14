# Proposal: 11-ticket-termico-58mm

## Why

Al pulsar **Imprimir** en el comprobante de venta, actualmente el navegador genera **2 páginas PDF en blanco** porque las reglas `@media print` usan `visibility: hidden` (dejando intacta la altura de 2 páginas del `AppShell` detrás del diálogo) mientras `.printable-receipt` queda atrapado con `position: fixed` dentro de un portal Radix `<DialogContent>` con `transform` y `overflow-y: auto`. Además, el diseño actual está configurado para `80mm` con rejillas de 2–3 columnas anchas que no se adaptan al ancho imprimible de **48 mm (rollo de 58 mm)** de la impresora térmica **YHD-58C (Mini)** del cliente.

## What Changes

- **Motor de impresión aislado para ticket térmico de 58 mm (`frontend/src/lib/print-receipt.ts`):**
  - Crear un generador HTML dedicado para impresión térmica de **58 mm** (ancho útil **48 mm**, `@page { size: 58mm auto; margin: 0; }`) que imprime mediante un `<iframe>` oculto con documento autónomo (sin `AppShell`, sin portal Radix, sin `visibility: hidden`), eliminando por completo las páginas en blanco tanto al guardar en PDF como al imprimir en la **YHD-58C (Mini)** vía diálogo de impresión del navegador/Windows.
  - Esperar a que `/logo-vm.png` cargue (con fallback silencioso si falla o tarda) antes de disparar `print()`, y limpiar el `<iframe>` al finalizar.
  - Escapar correctamente todos los textos dinámicos (nombre de producto, cliente, cajero, motivo de anulación, referencia de pago) para prevenir HTML roto o inyección.
- **Diseño fiel a ticket térmico 58 mm (`SaleReceiptDialog.tsx` + `styles.css`):**
  - Adaptar tanto la vista previa del modal (`SaleReceiptDialog.tsx`) como el documento impreso al formato compacto de **58 mm / 48 mm útiles** (~32 caracteres por línea):
    - Encabezado centrado: logo compacto en escala de grises y alto contraste, `Ferretería V&M`, *"Construimos tus sueños"* y `COMPROBANTE INTERNO (NO FISCAL)`.
    - Metadatos en filas compactas de 1 columna / clave-valor sin desbordamiento (`Nro.`, `Fecha`, `Cajero`, `Tasa BCV`, `Condición/Moneda`, `Estado`, `Cliente`/`Vence` si aplica).
    - Detalle de ítems en **2 líneas por producto** optimizado para 48 mm: línea 1 con nombre del producto (y etiqueta oferta/autorizado si aplica); línea 2 con `cantidad unidad × P.Unit` a la izquierda y `Subtotal` alineado a la derecha.
    - Totales resaltados en `USD` y `Bs.`, desglose de pagos recibidos (con referencia si existe), vuelto (si aplica), bloque de anulación (si `CANCELLED`), pie de página y margen inferior de avance (`6mm`) para corte limpio en la YHD-58C.
  - Corregir también `@media print` en `frontend/src/styles.css` con `@page { size: 58mm auto; margin: 0; }` y ocultamiento por `display: none` como respaldo si el usuario usa `Ctrl+P`.
- **Tests (`frontend/src/test/receipt-print.test.tsx` / `pos.test.tsx`):**
  - Verificar generación del HTML térmico 58 mm (regla `@page { size: 58mm auto; margin: 0; }`, ancho útil 48 mm, escapado HTML, todos los campos del comprobante, crédito/contado/mixto/anulado) e invocación limpia del flujo de impresión sin producir páginas en blanco.

## Capabilities

### New Capabilities

*(Ninguna — perfecciona el comprobante imprimible existente del módulo POS.)*

### Modified Capabilities

- `ui-pos-cash-dashboard`: Adaptar el comprobante interno no fiscal al formato térmico de **58 mm** (ancho útil **48 mm**, compatible con impresora **YHD-58C Mini**) y reemplazar el flujo de impresión propenso a páginas en blanco por un documento de impresión aislado con `@page { size: 58mm auto; margin: 0; }`.

## Impact

- **Frontend:** Nuevo módulo `frontend/src/lib/print-receipt.ts`, actualización de `frontend/src/components/app/SaleReceiptDialog.tsx` y `frontend/src/styles.css`, y tests en `frontend/src/test/receipt-print.test.tsx` (manteniendo compatibilidad con `pos.test.tsx`).
- **Backend:** Ningún cambio requerido (respeta la restricción de `docs/context/01-reglas-negocio.md`: impresión desde navegador sin drivers nativos ESC/POS).
