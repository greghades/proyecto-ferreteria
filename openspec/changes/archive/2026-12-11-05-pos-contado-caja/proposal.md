# Propuesta: 05-pos-contado-caja (POS de Contado con Pagos Mixtos, Oferta Divisas, Comprobante Imprimible, Anulación y Resumen Diario de Caja)

## Por qué
Con el catálogo, el control estricto de inventario y la importación masiva ya conectados a PostgreSQL, las pantallas de **Punto de Venta (`/pos`)** y **Dashboard (`/`)** siguen operando sobre datos simulados en memoria (`useStore()`): usan métodos de pago ficticios que no coinciden con `payment_methods`, no descuentan stock real en `inventory_movements`, no aplican la regla de `offer_price_usd` exclusivamente para pagos 100% USD, no bloquean productos con `"Precio pendiente"`, carecen de negociación exclusiva para `ADMIN`, no ofrecen comprobante imprimible con la identidad de **Ferretería V&M**, no permiten anular ventas con devolución auditable de stock y no consolidan un Resumen Diario de Caja real. Este slice cierra el flujo completo de venta de contado en mostrador y el cuadre diario de caja.

## Qué cambia
1. **Migración Flyway (`V5__init_pos_cash_sales.sql`):**
   - Creación de la secuencia `sale_receipt_number_seq` y las tablas `sales`, `sale_items` y `sale_payments` alineadas a `docs/context/02-modelo-datos.md`.
   - Precisión estricta `NUMERIC(14,4)` para precios, cantidades, tasas, totales y pagos, y `NUMERIC(16,6)` para `historical_unit_cost_base_usd`.
   - Integridad en BD: `CHECK (payment_condition IN ('CASH', 'CREDIT'))`, `CHECK (currency IN ('USD', 'VES', 'MIXED'))`, `CHECK (payment_condition = 'CASH' OR currency <> 'MIXED')` (defensa en profundidad para moneda única en crédito), `CHECK (sale_status IN ('CONFIRMED', 'CANCELLED'))`, `CHECK (amount > 0)` y `CHECK (quantity_base > 0)`.
   - `customer_id BIGINT NULL` preparado para la FK de `customers` en el Slice 6 (`06-clientes-cxc`).
2. **Backend (`com.ferreteriavm.api.sales` y `com.ferreteriavm.api.paymentmethod`):**
   - **Catálogo de métodos de pago (`GET /api/payment-methods`):** Expone los 6 métodos activos seeded en `V1` (`Zelle`, `Binance`, `Efectivo USD`, `Punto de Venta`, `Transferencia VES`, `Efectivo VES`) para `ADMIN` y `OPERATOR`.
   - **Registro de venta de contado (`POST /api/sales`, `ADMIN` y `OPERATOR`):**
     - Validación de productos activos, bloqueo estricto de productos con **"Precio pendiente"** (`sale_price <= 0`), validación de presentaciones vendibles (`product_units.can_sell`) y `allows_fraction`.
     - Determinación automática de `sales.currency` (`USD`, `VES` o `MIXED`) a partir de los pagos enviados.
     - Aplicación automática de `offer_price_usd` **exclusivamente** cuando la totalidad de la venta se cobra en `USD` (`sales.currency = 'USD'`); en cobros `VES` o `MIXED` se aplica obligatoriamente el precio regular `sale_price` y su conversión a la tasa BCV vigente.
     - Negociación de precio manual por línea (`negotiatedUnitPriceUsd`) **exclusiva de `ADMIN`** (`403 Forbidden` si lo intenta un `OPERATOR`), persistiendo `authorized_by_user_id`, recalculando `effective_markup_pct` sobre el costo histórico sin modificar el catálogo y registrando auditoría.
     - Validación con `BigDecimal` de que la suma de `amount_reference_usd` cubra `total_amount_usd` (soportando pagos mixtos y cálculo de vuelto).
     - Descuento atómico de inventario vía `InventoryService.applyMovement(..., EXIT, SALE, sale.id, ...)` dentro de `@Transactional`, garantizando cero stock negativo y rollback completo ante insuficiencia.
     - Registro de auditoría en `audit_logs`.
   - **Consulta de ventas y comprobante (`GET /api/sales`, `GET /api/sales/{id}`):** Accesible para `ADMIN` y `OPERATOR`; omite `historicalUnitCostBaseUsd` y `effectiveMarkupPct` cuando el usuario autenticado es `OPERATOR`.
   - **Anulación de venta (`POST /api/sales/{id}/cancel`, exclusivo `ADMIN`):** Exige motivo obligatorio, valida estado `CONFIRMED`, marca `CANCELLED` con `cancelled_at` y `cancellation_reason`, devuelve existencias vía `InventoryService.applyMovement(..., ENTRY, CANCELLATION, sale.id, ...)` y registra auditoría en `audit_logs`.
   - **Resumen Diario de Caja (`GET /api/cash-summary?date=YYYY-MM-DD`, exclusivo `ADMIN`):** Consolida totales de ventas confirmadas/anuladas del día (usando snapshots históricos inmutables) y desglose de ingresos por moneda (`USD`/`VES`) y por cada método de pago activo.
3. **Frontend (`frontend/src/routes/pos.tsx`, `frontend/src/routes/index.tsx` y `frontend/src/services/api.ts`):**
   - Migración completa de `/pos` a la API real (eliminando `useStore()`): buscador de mostrador con stock real y bloqueo visual de `"Precio pendiente"`, soporte de presentaciones vendibles, cobro con los 6 métodos reales y pagos mixtos en tiempo real, aplicación/reversión dinámica de `offer_price_usd` según si el cobro es 100% USD o incluye VES, negociación de precio por línea visible solo para `ADMIN`, comprobante interno no fiscal imprimible (`@media print`) con logo de **Ferretería V&M** en escala de grises y eslogan *"Construimos tus sueños"*, y listado de ventas del día con reimpresión y anulación exclusiva para `ADMIN`.
   - Migración completa de `/` (Dashboard + Resumen Diario de Caja, exclusivo `ADMIN`) a la API real (eliminando `useStore()`): KPIs reales del día, Resumen Diario de Caja con selector de fecha y desglose por moneda/método de pago, últimos movimientos de inventario, ventas recientes y alertas de stock bajo.

## Capacidades (Specs)

### New Capabilities
- `pos-cash-sales`: Registro transaccional de ventas de contado (`CASH`) con pagos mixtos (`sale_payments`), bloqueo de productos con precio pendiente y stock insuficiente, negociación de precios exclusiva `ADMIN`, consulta de ventas/comprobantes con ocultamiento de costos para `OPERATOR` y anulación exclusiva `ADMIN` con devolución de stock y auditoría.
- `cash-daily-summary`: Consolidación diaria de caja por fecha, moneda (`USD`/`VES`) y método de pago sobre snapshots históricos inmutables, exclusiva para `ADMIN`.
- `ui-pos-cash-dashboard`: Pantallas `/pos` y `/` conectadas a la API real (sin `useStore()`), cobro mixto con oferta divisas 100% USD, negociación exclusiva `ADMIN`, comprobante imprimible (`@media print`) con identidad **Ferretería V&M**, anulación de ventas y Resumen Diario de Caja.

### Modified Capabilities
- `pos-currency-offer`: Se amplía para detallar la evaluación en tiempo real en el carrito POS y la validación obligatoria en backend al confirmar una venta `CASH` (100% USD vs. `VES` / `MIXED`) y su interacción con precios negociados por `ADMIN`.

## Fuera de Alcance (estricto en este slice)
- **Ventas a crédito (`CREDIT`), CRUD de Clientes y Cuentas por Cobrar (`accounts_receivable`, `customer_payments`):** Corresponden al Slice 6 (`06-clientes-cxc`).
- **Compras a proveedores y Cuentas por Pagar (`accounts_payable`):** Corresponden al Slice 7 (`07-compras-cxp`).
- **Integración fiscal SENIAT o drivers nativos de impresora térmica (ESC/POS):** Solo comprobante interno no fiscal imprimible desde el navegador (`@media print`).
- **Presupuestos (`presupuesto en bs` / `presupuesto en $`) y Gastos Operativos:** Fuera de alcance del MVP (`docs/context/01-reglas-negocio.md` §8).

## Impacto
- **Base de datos:** Nueva migración `backend/src/main/resources/db/migration/V5__init_pos_cash_sales.sql` (`sales`, `sale_items`, `sale_payments`, `sale_receipt_number_seq`).
- **Backend:** Nuevo `PaymentMethodController` en `com.ferreteriavm.api.paymentmethod`, nuevo paquete `com.ferreteriavm.api.sales` (entidades, repositorios, DTOs, `SaleService`, `CashSummaryService`, `SaleController`, `CashSummaryController`), actualización de `SecurityConfig` y suite `PosCashSalesIntegrationTest`.
- **Frontend:** Ampliación de `frontend/src/services/api.ts`, migración de `frontend/src/routes/pos.tsx` y `frontend/src/routes/index.tsx`, estilos `@media print` en `frontend/src/styles.css`, y suites de pruebas `frontend/src/test/pos.test.tsx` y `frontend/src/test/dashboard.test.tsx`.
