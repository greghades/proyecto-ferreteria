# Spec Delta: ui-pos-cash-dashboard

## MODIFIED Requirements

### Requirement: Comprobante interno no fiscal imprimible con identidad Ferretería V&M
Al confirmar una venta o al consultar una venta existente, el sistema SHALL mostrar un modal de **Comprobante Interno (No Fiscal)** adaptado al formato térmico de **58 mm** (ancho útil **48 mm**, compatible con impresora térmica de escritorio **YHD-58C Mini**) que incluya: logo oficial de **Ferretería V&M** (`/logo-vm.png`, renderizado en escala de grises y alto contraste al imprimir), eslogan *"Construimos tus sueños"*, número de comprobante (`VTA-XXXXXX`), fecha/hora, cajero, tasa BCV aplicada, condición/moneda, cliente/vencimiento (si es crédito), detalle de ítems en formato compacto de 2 líneas por producto (sin desbordar 48 mm), total en `USD` y `VES`, desglose de métodos de pago recibidos, vuelto (si aplica), aviso de anulación (si `CANCELLED`) y botón **Imprimir**.

#### Scenario: Impresión limpia del comprobante desde el navegador
- **WHEN** el usuario abre el comprobante de una venta confirmada y pulsa **Imprimir**
- **THEN** el sistema genera un documento de impresión aislado (vía `<iframe>` dedicado con `@page { size: 58mm auto; margin: 0; }` y ancho imprimible de `48mm`) conteniendo únicamente el ticket térmico monocromático de **Ferretería V&M**, invoca `print()` sin generar páginas en blanco del `AppShell` ni del modal, y limpia el `<iframe>` al finalizar

#### Scenario: Vista previa fiel a ticket de 58 mm y manejo de ítems largos o ventas anuladas/crédito
- **WHEN** el usuario visualiza un comprobante con nombres largos de productos, pagos mixtos, venta a crédito o venta anulada
- **THEN** la vista previa en `SaleReceiptDialog` y el HTML de impresión de 58 mm muestran cada ítem en 2 líneas compactas sin cortes horizontales, incluyen el estado `ANULADA` con su motivo cuando corresponda o la nota de saldo pendiente en `Cuentas por Cobrar` para ventas a crédito, y reservan margen inferior de avance para corte limpio del papel térmico
