# 01 — Reglas de Negocio y Alcance del MVP (Entrega Enero)

## 1. Usuarios, Roles y Matriz de Permisos
El sistema maneja usuarios individuales con trazabilidad de operaciones y **dos perfiles fijos** (`ADMIN` y `OPERATOR`), respaldados por las tablas `roles` y `users` en PostgreSQL.

| Capacidad / Acción | Administrador (`ADMIN`) | Operador (`OPERATOR`) |
| :--- | :---: | :---: |
| Consultar catálogo, existencias y precios (USD / VES) | Sí | Sí |
| Ver costos de compra y márgenes de ganancia | Sí | No |
| Registrar ventas en POS (contado o crédito) y emitir comprobante | Sí | Sí |
| Registrar abonos de clientes (CxC)  | Sí | Sí |
| Negociar precios especiales o aplicar descuentos manuales en POS | **Sí (Exclusivo)** | No |
| Gestionar catálogo (productos, categorías, unidades, costos, márgenes) | **Sí (Exclusivo)** | No |
| Ejecutar importación masiva desde Excel | **Sí (Exclusivo)** | No |
| Realizar entradas, salidas manuales y ajustes de inventario | **Sí (Exclusivo)** | No |
| Registrar compras a proveedores y pagos de CxP | **Sí (Exclusivo)** | No |
| Anular ventas o compras confirmadas | **Sí (Exclusivo)** | No |
| Actualizar tasa de cambio (manual o forzar consulta BCV) | **Sí (Exclusivo)** | No |
| Gestionar usuarios y ver reportes/auditoría | **Sí (Exclusivo)** | No |

- **Auditoría (`audit_logs`):** Registrar obligatoriamente quién y cuándo realiza ajustes de stock, cambios de precios/costos, descuentos/precios negociados, anulaciones y pagos/abonos.

## 2. Monedas, Tasas de Cambio y Precisión Numérica
- **Monedas:** USD (base interna) y VES (alternativa).
- **Tasa de cambio:** Consulta automática BCV cuando haya Internet (fallo silencioso/no bloqueante si está offline) + ingreso manual (solo `ADMIN`).
- **Inmutabilidad histórica:** Cambiar la tasa vigente, el costo de referencia o el precio de catálogo JAMÁS altera ventas, compras, deudas ni pagos ya confirmados.
- **Precisión estricta (`NUMERIC` en PostgreSQL / `BigDecimal` en Java):**
  - Montos, precios, subtotales, totales, pagos y saldos: **4 decimales** (`NUMERIC(14,4)`).
  - Costo de referencia por unidad base: **6 decimales** (`NUMERIC(16,6)`).
  - Prohibido usar `float` o `double` para dinero o cantidades.

## 3. Catálogo, Códigos y Precios
- **Códigos (`products.code`):** Único. Permite ingreso manual (código de fabricante) o autogeneración interna si se deja vacío.
- **Costos y Márgenes:** Costo de referencia en USD + margen individual por producto (`markup_pct`, por defecto 40% según Excel actual) + soporte para precio manual (calcula margen efectivo sin sobrescribir el margen configurado).
- **Precio Oferta Divisas (`offer_price_usd`):** Campo opcional (`< sale_price`) para sugerir el precio promocional únicamente cuando el cliente paga la totalidad de la venta en divisas (100% USD). En catálogo y en bolívares (`VES`) siempre se mantiene el precio regular fijado (`sale_price`).
- **Presentaciones (`product_units`):** Conversiones fijas configurables por producto. Validar `allows_fraction` antes de aceptar decimales.

## 4. Inventario (Cero Stock Negativo)
- **Stock único** por producto en unidad base (`product_stock`).
- **Trazabilidad obligatoria:** Prohibido modificar `product_stock` directamente. Todo cambio (entrada, salida, ajuste, importación Excel, venta, compra o anulación) DEBE insertar en `inventory_movements` (`ENTRY`, `EXIT`, `ADJUSTMENT`) y actualizar `product_stock` en la misma transacción `@Transactional`.
- **Bloqueo estricto:** Rechazar cualquier operación que resulte en `quantity_base < 0`.
- **Alertas:** Resaltar productos con `quantity_base <= minimum_stock`.

## 5. Importación Masiva desde Excel (Solo Altas Nuevas)
- Plantilla oficial `.xlsx`/`.csv` con previsualización y validación fila por fila antes de confirmar (solo `ADMIN`).
- **Duplicados:** Omitir/rechazar códigos existentes (no sobrescribir).
- **Carga en dos tiempos:** Permitir costo/precio en `0` o vacío marcando el producto como **"Precio pendiente"** (bloqueado para venta en POS hasta asignar precio > 0).
- Si trae `stock_inicial > 0`, generar movimiento `ENTRY` (`EXCEL_IMPORT`).

## 6. Punto de Venta (POS) y Cuentas por Cobrar (CxC)
- **Ventas de Contado (`CASH`) — Pagos Mixtos permitidos:** Una venta de contado puede cobrarse en USD, en VES o mediante **pagos mixtos** (combinando múltiples métodos y monedas en `sale_payments`, ej. Zelle + Punto de Venta + Efectivo VES). La suma de `amount_reference_usd` de sus pagos debe cubrir el `total_amount_usd` de la venta.
- **Ventas a Crédito (`CREDIT` / CxC) — Moneda Única estricta:** Toda cuenta por cobrar se fija en **100% USD** o **100% VES**. **Nunca se mezclan monedas** en un crédito ni en sus abonos (`customer_payments.currency` debe coincidir con `accounts_receivable.currency`).
- **Métodos de pago:** `Zelle`, `Binance`, `Efectivo USD`, `Punto de Venta`, `Transferencia VES`, `Efectivo VES`.
- **Descuento en divisas / Negociación:**
  - Si la venta de contado se paga **100% en USD**, el sistema sugiere/aplica `offer_price_usd` (si el producto lo tiene). En pagos en `VES` o pagos mixtos (`MIXED`, ej. USD + VES) aplica obligatoriamente el precio regular `sale_price` (y su conversión a tasa BCV).
  - Cualquier descuento manual adicional o precio negociado por línea es **exclusivo del `ADMIN`** (el `OPERATOR` no puede alterar precios) y queda registrado históricamente sin modificar el catálogo.
- **Anulación:** Exclusiva del `ADMIN` con motivo obligatorio (bloqueada si tiene abonos/pagos que requieran reversión); devuelve stock con movimiento `ENTRY`.
- **Comprobante y Caja:** Comprobante interno no fiscal imprimible desde el navegador (desglosando los métodos de pago recibidos) + Resumen Diario de Caja por moneda y método de pago (incluyendo cobranzas recibidas).

## 7. Compras y Cuentas por Pagar (CxP)
- **Registro de compras / facturas de proveedores (solo `ADMIN`):** Al confirmar una compra, incrementa stock (`ENTRY` en `inventory_movements`) y genera obligación en `accounts_payable` (contado o crédito).
- **Alertas de vencimiento:** Mostrar alertas visuales para compras a crédito próximas a vencer o vencidas.
- **Abonos a proveedores:** Registrar pagos parciales/totales reduciendo el saldo pendiente sin alterar el stock.

## 8. Fuera de Alcance (NO IMPLEMENTAR EN ESTA ENTREGA)
- Pagos mixtos en Cuentas por Cobrar (créditos) o distribución de un solo pago entre múltiples deudas.
- Módulo de Gastos Operativos y reportes financieros contables avanzados.
- Calibración por peso para tornillería.
- Presupuestos (`presupuesto en bs` / `presupuesto en $`).
- Respaldos automáticos cifrados a VPS y botón `pg_dump` (diferidos).
- Drivers de impresora térmica nativa (ESC/POS) e integración fiscal SENIAT.
