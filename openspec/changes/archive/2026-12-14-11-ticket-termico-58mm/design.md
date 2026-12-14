# Design: 11-ticket-termico-58mm

## Context

Actualmente `SaleReceiptDialog.tsx` llama directamente a `window.print()` confiando en reglas `@media print` en `styles.css` basadas en `body * { visibility: hidden; }` + `.printable-receipt { position: fixed; max-width: 80mm; }`. En navegadores Chromium/Edge/Firefox, `visibility: hidden` preserva el flujo completo del `AppShell` (generando 2 páginas de altura) mientras que el portal Radix `<DialogContent>` (`position: fixed`, `transform`, `overflow-y: auto`) recorta o suprime `.printable-receipt`, produciendo **2 páginas PDF en blanco**. Además, la impresora del cliente es una **YHD-58C (Mini) de 58 mm** con ancho imprimible efectivo de **48 mm** (~32 columnas). Ver `proposal.md` y `specs/ui-pos-cash-dashboard/spec.md`.

## Goals / Non-Goals

**Goals:**
- Eliminar por completo las 2 páginas en blanco tanto al imprimir en PDF como en la **YHD-58C (Mini) de 58 mm** usando impresión mediante un `<iframe>` oculto con documento HTML autónomo.
- Optimizar tipografía, contrastes monocromáticos, espaciado y estructura de líneas para **58 mm de rollo / 48 mm imprimibles** (`@page { size: 58mm auto; margin: 0; }`).
- Alinear la vista previa dentro de `SaleReceiptDialog.tsx` al mismo diseño compacto de ticket de 58 mm para que lo que ve el cajero coincida con el papel impreso.
- Mantener la arquitectura 100% navegador sin drivers nativos ESC/POS (respetando `docs/context/01-reglas-negocio.md`).

**Non-Goals:**
- No se implementan drivers nativos ESC/POS, WebUSB ni WebSerial (explicitamente fuera de alcance del MVP).
- No se modifican endpoints del backend ni el esquema de base de datos.

## Decisions

1. **Impresión vía `<iframe>` oculto autónomo (`printThermalReceipt58mm(sale)`):**
   - *Decisión:* Crear `frontend/src/lib/print-receipt.ts` con dos funciones puras/testeables:
     - `buildThermalReceipt58mmHtml(sale: SaleDetailDto, origin?: string): string` — genera un documento `<!DOCTYPE html>` mínimo con `@page { size: 58mm auto; margin: 0; }`, `body { width: 58mm; margin: 0; padding: 2mm 4mm 6mm 4mm; box-sizing: border-box; font-family: ui-monospace, 'Courier New', monospace; font-size: 10px; line-height: 1.25; color: #000; background: #fff; }` (ancho de contenido útil ≈ `48mm–50mm`), logo `/logo-vm.png` en escala de grises y alto contraste (`filter: grayscale(100%) contrast(150%)`, `max-height: 36px`), y todos los textos escapados con `escapeHtml`.
     - `printThermalReceipt58mm(sale: SaleDetailDto): Promise<void>` — crea un `<iframe>` oculto (`position: fixed; width: 0; height: 0; border: 0; opacity: 0; pointer-events: none;`), escribe el HTML mediante `srcdoc` (o `doc.open()/write()/close()`), espera a que la imagen del logo cargue (o timeout de seguridad de `500ms`), llama a `iframe.contentWindow.focus()` + `iframe.contentWindow.print()`, y remueve el `<iframe>` en `afterprint` (con respaldo de limpieza tras timeout).
   - *Por qué `<iframe>` en lugar de `window.print()` sobre el DOM principal:* Aísla completamente el ticket del `AppShell`, los portales Radix UI, las animaciones y las alturas `min-h-screen`, haciendo imposible que el navegador imprima páginas en blanco del fondo.

2. **Diseño de 2 líneas por ítem para 48 mm útiles:**
   - *Decisión:* En 48 mm (~32 caracteres), una tabla de 3 columnas (`Producto | P.Unit | Subtotal`) rompe los nombres en 4–5 líneas ilegibles. Usar:
     - Línea 1: **Nombre del producto** (en negrita, con salto de línea natural) + código/etiqueta (`Oferta USD` / `Precio autorizado`) en texto compacto si aplica.
     - Línea 2: `cantidad unidad × P.Unit` a la izquierda y **Subtotal** en negrita a la derecha (`display: flex; justify-content: space-between;`).
   - Esto garantiza legibilidad impecable en la YHD-58C (Mini) incluso con nombres largos de artículos ferreteros.

3. **Respaldo `@media print` en `styles.css`:**
   - *Decisión:* Actualizar `@media print` en `frontend/src/styles.css` agregando `@page { size: 58mm auto; margin: 0; }` y ajustando `.printable-receipt` a `width: 58mm; max-width: 58mm;` para mantener coherencia incluso si un usuario presiona `Ctrl+P` manualmente.

## Risks / Trade-offs

- **[Bloqueo o retraso al cargar `/logo-vm.png` en el `<iframe>`]** → Se usa una promesa con timeout corto (`400ms`) + `onerror` no bloqueante para que la impresión siempre se dispare aunque el logo tarde o no exista.
- **[Configuración del driver de Windows de la YHD-58C]** → En Windows el diálogo de impresión debe tener seleccionada la impresora `YHD-58C` (o `POS-58`), tamaño de papel `58mm` y márgenes `Ninguno` (el `@page { size: 58mm auto; margin: 0; }` ya preconfigura esto automáticamente en Chrome/Edge). Se agrega una breve pista discreta en el modal (`Formato térmico 58 mm`).
