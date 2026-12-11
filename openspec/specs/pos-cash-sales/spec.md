# pos-cash-sales Specification

## Purpose
Define el registro transaccional de ventas de contado (`CASH`) en el Punto de Venta (`POS`), con soporte de pagos mixtos (`sale_payments`), bloqueo de stock negativo y productos con precio pendiente, negociación de precios exclusiva para `ADMIN`, ocultamiento de costos/márgenes para `OPERATOR` y anulación auditable con devolución de existencias.

## Requirements

### Requirement: Consulta de métodos de pago activos para POS
El sistema SHALL exponer `GET /api/payment-methods` para usuarios autenticados (`ADMIN` y `OPERATOR`), devolviendo los métodos de pago activos configurados en `payment_methods` (`Zelle`, `Binance`, `Efectivo USD`, `Punto de Venta`, `Transferencia VES`, `Efectivo VES`) con su `id`, `name` y `currency` (`USD` | `VES`).

#### Scenario: Operador consulta métodos de pago disponibles
- **WHEN** un usuario autenticado con rol `OPERATOR` o `ADMIN` invoca `GET /api/payment-methods`
- **THEN** el sistema responde `200 OK` con los 6 métodos de pago activos y su moneda correspondiente (`USD` o `VES`)

---

### Requirement: Registro transaccional de venta de contado con pagos mixtos y cero stock negativo
El sistema SHALL permitir a `ADMIN` y `OPERATOR` registrar ventas de contado (`payment_condition = 'CASH'`) mediante `POST /api/sales` en una única transacción `@Transactional`, aceptando uno o múltiples pagos en `sale_payments` (en `USD`, en `VES` o mixtos `USD` + `VES`). El sistema SHALL autogenerar un `receipt_number` único (`VTA-000001`), calcular todos los montos con `BigDecimal` (4 decimales; costo histórico 6 decimales), validar que la suma de `amount_reference_usd` cubra `total_amount_usd` y descontar stock vía `InventoryService.applyMovement(..., EXIT, SALE, sale.id, ...)` bloqueando cualquier operación que genere stock negativo.

#### Scenario: Venta de contado con pago mixto (USD + VES) descuenta inventario atómicamente
- **WHEN** un `OPERATOR` registra una venta `CASH` de 2 unidades de un producto con stock `10.0000`, `sale_price = 10.0000` USD y tasa vigente `60.0000` VES/USD, pagando `10.0000` USD en `Efectivo USD` y `600.0000` VES en `Punto de Venta`
- **THEN** el sistema responde `201 Created`, persiste `sales` con `currency = 'MIXED'`, `total_amount_usd = 20.0000`, `exchange_rate_value = 60.0000`, `sale_status = 'CONFIRMED'`, registra 2 filas en `sale_payments` (cada una con `amount_reference_usd = 10.0000`), crea un movimiento `EXIT` (`reference_type = 'SALE'`, `reference_id = sale.id`) dejando `product_stock = 8.0000` y registra la operación en `audit_logs`

#### Scenario: Rechazo por stock insuficiente sin dejar registros parciales
- **WHEN** un usuario intenta registrar una venta de 5 unidades de un producto con stock `3.0000`
- **THEN** el sistema rechaza la operación con `400 Bad Request` indicando stock insuficiente y ejecuta rollback completo (sin crear filas en `sales`, `sale_items`, `sale_payments` ni `inventory_movements`, y manteniendo `product_stock = 3.0000`)

#### Scenario: Rechazo por monto pagado insuficiente
- **WHEN** el total de la venta es `25.0000` USD y la suma de `amount_reference_usd` de `sale_payments` es `20.0000` USD
- **THEN** el sistema rechaza la venta con `400 Bad Request` indicando que el pago no cubre el total de la venta

#### Scenario: Bloqueo de venta para productos con Precio pendiente o inactivos
- **WHEN** un usuario intenta vender un producto con `sale_price = 0.0000` ("Precio pendiente") o `is_active = false`
- **THEN** el sistema rechaza la operación con `400 Bad Request` indicando que el producto no está habilitado para venta hasta asignar un precio válido

#### Scenario: Venta por presentación vendible y validación de fracciones
- **WHEN** un usuario vende un producto usando una presentación `product_unit` con `can_sell = true` y `conversion_factor_to_base = 12.0000`, o intenta enviar una cantidad fraccionada (`1.5`) para una unidad con `allows_fraction = false`
- **THEN** para la presentación válida el sistema descuenta `quantity_entered * 12.0000` de `product_stock` guardando `conversion_factor_snapshot = 12.0000`; y para la cantidad fraccionada prohibida rechaza con `400 Bad Request`

---

### Requirement: Negociación de precio o descuento manual exclusiva de ADMIN
El sistema SHALL permitir especificar `negotiatedUnitPriceUsd` por línea de venta exclusivamente al rol `ADMIN`. El precio negociado SHALL guardarse en `sale_items.negotiated_unit_price` con `authorized_by_user_id = currentUser.id`, recalcular `effective_markup_pct` sobre `historical_unit_cost_base_usd`, quedar registrado en `audit_logs` y NEVER modificar `products.sale_price` ni `products.offer_price_usd`.

#### Scenario: ADMIN negocia precio especial en una línea sin alterar el catálogo
- **WHEN** un `ADMIN` registra una venta `CASH` enviando `negotiatedUnitPriceUsd = 14.0000` para un producto con `sale_price = 16.9000`
- **THEN** el sistema confirma la venta cobrando `14.0000` USD en esa línea, persiste `catalog_unit_price = 16.9000`, `negotiated_unit_price = 14.0000`, `authorized_by_user_id = admin.id`, mantiene intacto `products.sale_price = 16.9000` en catálogo y registra la autorización en `audit_logs`

#### Scenario: OPERATOR intenta enviar un precio negociado
- **WHEN** un `OPERATOR` envía `negotiatedUnitPriceUsd` en cualquier línea de `POST /api/sales`
- **THEN** el sistema rechaza la solicitud con `403 Forbidden`

---

### Requirement: Consulta de ventas y ocultamiento de costos/márgenes para OPERATOR
El sistema SHALL exponer `GET /api/sales` (con filtros opcionales por fecha `date` y estado `status`) y `GET /api/sales/{id}` (detalle completo del comprobante con ítems, pagos y vuelto) para `ADMIN` y `OPERATOR`, omitiendo (`null`) los campos de costo y margen (`historicalUnitCostBaseUsd`, `effectiveMarkupPct`) cuando el usuario autenticado tiene rol `OPERATOR`.

#### Scenario: OPERATOR consulta el comprobante de una venta
- **WHEN** un `OPERATOR` invoca `GET /api/sales/{id}`
- **THEN** el sistema responde `200 OK` con cabecera, ítems, precios, totales, tasa aplicada y desglose de pagos, pero `historicalUnitCostBaseUsd` y `effectiveMarkupPct` son `null`

#### Scenario: Inmutabilidad histórica al cambiar tasa o precio de catálogo
- **WHEN** después de confirmar una venta se actualiza la tasa de cambio vigente o el `sale_price` del producto en catálogo y se vuelve a consultar `GET /api/sales/{id}`
- **THEN** la venta conserva exactamente sus valores históricos (`exchange_rate_value`, `catalog_unit_price`, `line_total`, `total_amount_usd`, `total_original_amount` y `sale_payments`)

---

### Requirement: Anulación de venta exclusiva de ADMIN con devolución de stock y auditoría
El sistema SHALL exponer `POST /api/sales/{id}/cancel` exclusivamente para `ADMIN`, exigiendo un `reason` no vacío. Al anular una venta en estado `CONFIRMED`, el sistema SHALL actualizar `sale_status = 'CANCELLED'`, registrar `cancelled_at` y `cancellation_reason`, devolver al inventario la cantidad exacta (`quantity_base`) de cada ítem mediante `InventoryService.applyMovement(..., ENTRY, CANCELLATION, sale.id, ...)` y registrar el evento en `audit_logs`.

#### Scenario: ADMIN anula una venta confirmada y se devuelve el stock
- **WHEN** un `ADMIN` invoca `POST /api/sales/{id}/cancel` con `reason = "Error de facturación en mostrador"` sobre una venta `CONFIRMED`
- **THEN** el sistema responde `200 OK`, cambia `sale_status` a `CANCELLED`, registra movimientos `ENTRY` (`reference_type = 'CANCELLATION'`, `reference_id = sale.id`) restaurando `product_stock` y guarda la traza en `audit_logs`

#### Scenario: Rechazo de anulación por OPERATOR, motivo vacío o venta ya anulada
- **WHEN** un `OPERATOR` intenta invocar `POST /api/sales/{id}/cancel`
- **THEN** el sistema responde `403 Forbidden`
- **WHEN** un `ADMIN` envía `reason` vacío o intenta anular una venta que ya está en estado `CANCELLED`
- **THEN** el sistema responde `400 Bad Request`
