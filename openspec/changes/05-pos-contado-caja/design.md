# Diseño Técnico: 05-pos-contado-caja

## 1. Contexto y Alcance
Este diseño implementa el **Slice 5 (`05-pos-contado-caja`)** sobre la arquitectura existente:
- **Backend:** Spring Boot (`com.ferreteriavm.api`), Flyway (`V1`–`V4` ya aplicados), JPA + PostgreSQL 16 (y H2 `MODE=PostgreSQL` en tests), `InventoryService.applyMovement(...)` con bloqueo pesimista en `product_stock`, `ExchangeRateService.getCurrentRate()`, `AuditService.log(...)` y `payment_methods` ya sembrada en `V1`.
- **Frontend:** React + Vite + TanStack Router + TanStack Query + Tailwind CSS (`frontend/src/routes/pos.tsx`, `frontend/src/routes/index.tsx`, `frontend/src/services/api.ts`, `frontend/src/styles.css`).

## 2. Decisiones de Diseño Clave

### 2.1 Esquema de Base de Datos (`V5__init_pos_cash_sales.sql`)
- Se crea la secuencia `sale_receipt_number_seq` (START WITH 1 INCREMENT BY 1) para emitir códigos legibles únicos `VTA-000001`, `VTA-000002`, etc. (evitando colisiones en concurrencia y compatible con PostgreSQL 16 y H2 `MODE=PostgreSQL` vía `SELECT NEXTVAL('sale_receipt_number_seq')`).
- **Tabla `sales`:**
  - `id BIGSERIAL PRIMARY KEY`
  - `receipt_number VARCHAR(32) NOT NULL UNIQUE`
  - `customer_id BIGINT NULL` *(sin FK en V5; la tabla `customers` y su FK se agregan en Slice 6)*
  - `created_by_user_id BIGINT NOT NULL REFERENCES users (id)`
  - `exchange_rate_id BIGINT NOT NULL REFERENCES exchange_rates (id)`
  - `sale_date DATE NOT NULL`
  - `registered_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
  - `currency VARCHAR(10) NOT NULL CHECK (currency IN ('USD', 'VES', 'MIXED'))`
  - `exchange_rate_value NUMERIC(14, 4) NOT NULL CHECK (exchange_rate_value > 0)`
  - `total_original_amount NUMERIC(14, 4) NOT NULL CHECK (total_original_amount > 0)`
  - `total_amount_usd NUMERIC(14, 4) NOT NULL CHECK (total_amount_usd > 0)`
  - `payment_condition VARCHAR(16) NOT NULL CHECK (payment_condition IN ('CASH', 'CREDIT'))`
  - `sale_status VARCHAR(16) NOT NULL CHECK (sale_status IN ('CONFIRMED', 'CANCELLED'))`
  - `cancelled_at TIMESTAMP WITH TIME ZONE NULL`
  - `cancellation_reason VARCHAR(500) NULL`
  - Constraint de invariante: `CONSTRAINT chk_sales_credit_single_currency CHECK (payment_condition = 'CASH' OR currency <> 'MIXED')`.
- **Tabla `sale_items`:**
  - `id BIGSERIAL PRIMARY KEY`
  - `sale_id BIGINT NOT NULL REFERENCES sales (id)`
  - `product_id BIGINT NOT NULL REFERENCES products (id)`
  - `product_unit_id BIGINT NULL REFERENCES product_units (id)`
  - `authorized_by_user_id BIGINT NULL REFERENCES users (id)`
  - `quantity_entered NUMERIC(14, 4) NOT NULL CHECK (quantity_entered > 0)`
  - `conversion_factor_snapshot NUMERIC(14, 4) NOT NULL CHECK (conversion_factor_snapshot > 0)`
  - `quantity_base NUMERIC(14, 4) NOT NULL CHECK (quantity_base > 0)`
  - `catalog_unit_price NUMERIC(14, 4) NOT NULL CHECK (catalog_unit_price > 0)` *(precio unitario USD correspondiente al catálogo/oferta por la presentación vendida)*
  - `negotiated_unit_price NUMERIC(14, 4) NULL CHECK (negotiated_unit_price IS NULL OR negotiated_unit_price > 0)`
  - `historical_unit_cost_base_usd NUMERIC(16, 6) NOT NULL CHECK (historical_unit_cost_base_usd >= 0)`
  - `effective_markup_pct NUMERIC(8, 4) NULL`
  - `line_total NUMERIC(14, 4) NOT NULL CHECK (line_total > 0)` *(en USD, `effectiveUnitPrice * quantity_entered`)*
- **Tabla `sale_payments`:**
  - `id BIGSERIAL PRIMARY KEY`
  - `sale_id BIGINT NOT NULL REFERENCES sales (id)`
  - `payment_method_id BIGINT NOT NULL REFERENCES payment_methods (id)`
  - `exchange_rate_id BIGINT NOT NULL REFERENCES exchange_rates (id)`
  - `user_id BIGINT NOT NULL REFERENCES users (id)`
  - `currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES'))`
  - `amount NUMERIC(14, 4) NOT NULL CHECK (amount > 0)`
  - `exchange_rate_value NUMERIC(14, 4) NOT NULL CHECK (exchange_rate_value > 0)`
  - `amount_reference_usd NUMERIC(14, 4) NOT NULL CHECK (amount_reference_usd > 0)`
  - `paid_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
  - `reference VARCHAR(120) NULL`
- **Índices:** `idx_sales_date_status (sale_date DESC, sale_status, id DESC)`, `idx_sale_items_sale (sale_id)`, `idx_sale_payments_sale (sale_id)`, `idx_sale_payments_method_paid (payment_method_id, paid_at DESC)`.

### 2.2 Reglas de Cálculo Financiero (`BigDecimal`, escala 4 y 6, `RoundingMode.HALF_UP`)
1. **Determinación de `sales.currency`:**
   - Se validan todos los `paymentMethodId` contra `payment_methods` activos.
   - `hasUsd = any(pm.currency == "USD")`, `hasVes = any(pm.currency == "VES")`.
   - Si `hasUsd && !hasVes` → `SaleCurrency.USD`.
   - Si `!hasUsd && hasVes` → `SaleCurrency.VES`.
   - Si `hasUsd && hasVes` → `SaleCurrency.MIXED`.
2. **Precio unitario por línea (con oferta divisas y presentaciones):**
   - Si `productUnitId == null`: `conversionFactor = 1.0000`, `allowsFraction = product.baseUnit.allowsFraction`.
   - Si `productUnitId != null`: validar que pertenece a `product`, que `productUnit.canSell == true`, y usar `conversionFactor = productUnit.conversionFactorToBase`, `allowsFraction = productUnit.allowsFraction`.
   - `quantityBase = quantityEntered * conversionFactor` (escala 4); validar fracciones en `quantityEntered` y `quantityBase`.
   - **Precio base aplicable (`basePriceUsd`):**
     - Si `sales.currency == USD` y `product.offerPriceUsd != null` → `basePriceUsd = product.offerPriceUsd` (con indicador `offerApplied = true` en respuesta).
     - En cualquier otro caso (`VES` o `MIXED`, o si no tiene oferta) → `basePriceUsd = product.salePrice`.
   - `catalogUnitPrice = basePriceUsd * conversionFactor` (escala 4).
   - **Negociación (`negotiatedUnitPriceUsd`):**
     - Si `negotiatedUnitPriceUsd != null`:
       - Verificar `currentUser.isAdmin()` (si es `OPERATOR` → `AccessDeniedException` → `403 Forbidden`).
       - Validar `negotiatedUnitPriceUsd > 0`.
       - `effectiveUnitPrice = negotiatedUnitPriceUsd` (escala 4), `authorizedByUser = currentUser`.
     - Si es `null`: `effectiveUnitPrice = catalogUnitPrice`.
   - `lineTotal = effectiveUnitPrice * quantityEntered` (escala 4).
   - **Margen efectivo histórico (`effective_markup_pct`):**
     - `effectiveUnitPriceBaseUsd = effectiveUnitPrice / conversionFactor` (escala 6).
     - Si `historicalUnitCostBaseUsd > 0`: `((effectiveUnitPriceBaseUsd - historicalUnitCostBaseUsd) / historicalUnitCostBaseUsd) * 100` (escala 4). Si el costo es `0`, `effective_markup_pct = null`.
3. **Totales, pagos y vuelto:**
   - `totalAmountUsd = sum(lineTotal)` (escala 4).
   - `totalVes = totalAmountUsd * exchangeRateValue` (escala 4).
   - `totalOriginalAmount = (currency == VES) ? totalVes : totalAmountUsd`.
   - Por cada pago en `sale_payments`:
     - `amountReferenceUsd = (pm.currency == USD) ? amount : amount / exchangeRateValue` (escala 4).
   - `paidUsd = sum(amountReferenceUsd)` (escala 4).
   - Validación de cobertura: si `paidUsd.add(new BigDecimal("0.0100")).compareTo(totalAmountUsd) < 0` → `BusinessException("El monto pagado no cubre el total de la venta")`. *(La tolerancia de `0.01` USD cubre exclusivamente el redondeo a 2 decimales cuando el cliente paga el total exacto en VES, ej. `totalVes` redondeado a 2 decimales).*
   - `changeUsd = max(0, paidUsd - totalAmountUsd)` (escala 4), `changeVes = changeUsd * exchangeRateValue` (escala 4).

### 2.3 Endpoints REST y RBAC (`SecurityConfig`)
- `GET /api/payment-methods` (`ADMIN`, `OPERATOR`) → Lista de métodos de pago activos (`PaymentMethodResponse`).
- `POST /api/sales` (`ADMIN`, `OPERATOR`) → Crea venta `CASH` (`CreateSaleRequest` → `201 Created` `SaleDetailResponse`). La negociación por línea se valida en servicio (`403` si `OPERATOR`).
- `GET /api/sales?date=YYYY-MM-DD&status=CONFIRMED|CANCELLED` (`ADMIN`, `OPERATOR`) → Lista de ventas ordenadas por `registeredAt DESC, id DESC` (`SaleSummaryResponse`).
- `GET /api/sales/{id}` (`ADMIN`, `OPERATOR`) → Detalle completo del comprobante (`SaleDetailResponse`). Oculta `historicalUnitCostBaseUsd` y `effectiveMarkupPct` (`null`) para `OPERATOR`.
- `POST /api/sales/{id}/cancel` (`ADMIN` exclusivo, `@PreAuthorize("hasRole('ADMIN')")` + `SecurityConfig`) → Anula venta (`CancelSaleRequest { reason }` → `200 OK` `SaleDetailResponse`).
- `GET /api/cash-summary?date=YYYY-MM-DD` (`ADMIN` exclusivo, `@PreAuthorize("hasRole('ADMIN')")` + `SecurityConfig`) → Resumen Diario de Caja (`CashDailySummaryResponse`):
  - `date`, `confirmedSalesCount`, `cancelledSalesCount`
  - `totalSalesUsd`, `totalSalesVes` *(suma histórica de `total_amount_usd` y `total_amount_usd * exchange_rate_value` de ventas `CONFIRMED`)*
  - `totalCollectedUsd`, `totalCollectedVes`, `totalCollectedReferenceUsd` *(suma real de `sale_payments` de ventas `CONFIRMED` agrupada por moneda)*
  - `byPaymentMethod`: lista con los 6 métodos activos (incluyendo métodos con `0.0000` para facilitar cuadre visual), indicando `paymentMethodId`, `paymentMethodName`, `currency`, `paymentCount`, `totalOriginalAmount`, `totalReferenceUsd`.

### 2.4 Arquitectura Frontend (`/pos`, `/`, Comprobante `@media print`)
- **Servicio HTTP (`frontend/src/services/api.ts`):** Agregar tipos y funciones `fetchPaymentMethods`, `createSale`, `fetchSales`, `fetchSaleDetail`, `cancelSale`, `fetchCashDailySummary`.
- **Utilidad de cálculo POS (`frontend/src/lib/payments.ts`):** Mantener y ampliar helper puro para evaluar si el set de pagos es 100% USD, calcular precios por línea (regular vs. `offerPriceUsd` vs. negociado `ADMIN`), total USD/VES, pagado, restante y vuelto con redondeo consistente.
- **Pantalla `/pos` (`frontend/src/routes/pos.tsx`):**
  - Eliminar `useStore()` y el arreglo local `methods`.
  - Consumir `/api/products` (búsqueda), `/api/payment-methods` (6 métodos reales), tasa vigente desde `useAuth()` y `/api/sales` (POST + listado de ventas del día).
  - Carrito: selector de presentación (`productUnits` con `canSell = true`), control de cantidad respetando `allowsFraction` y stock disponible, badge de oferta divisas cuando aplica 100% USD, y campo editable de precio negociado **solo si `isAdmin`**.
  - Panel de cobro: selector de los 6 métodos reales, campo opcional de referencia (ej. últimos dígitos Zelle/Punto), botón `"Restante"`, lista de pagos agregados con recálculo inmediato si se mezcla USD + VES, y botón `"Confirmar venta"`.
  - Comprobante imprimible (`SaleReceiptDialog` reutilizable entre `/pos` y `/`): bloque `.printable-receipt` con logo `/logo-vm.png` (`print:grayscale`), nombre **Ferretería V&M**, eslogan *"Construimos tus sueños"*, etiqueta `"COMPROBANTE INTERNO (NO FISCAL)"`, número `VTA-XXXXXX`, fecha, cajero, tasa aplicada, tabla de ítems, totales USD/VES, desglose de pagos, vuelto y botón **Imprimir** (`window.print()`).
  - Reglas `@media print` en `frontend/src/styles.css` para imprimir únicamente `.printable-receipt` con formato limpio sin sidebar ni botones.
  - Sección de **Ventas de hoy** debajo del POS con acciones **Ver comprobante** (ambos roles) y **Anular** (solo `ADMIN` con modal de motivo obligatorio).
- **Pantalla `/` (`frontend/src/routes/index.tsx`, `<AdminOnly>`):**
  - Eliminar `useStore()`.
  - Conectar con `useQuery` a `/api/cash-summary?date=...`, `/api/products`, `/api/inventory/alerts/low-stock`, `/api/inventory/movements` y `/api/sales?date=...`.
  - Mostrar los 4 KPIs reales, el panel **Resumen Diario de Caja** con selector de fecha (`<input type="date">`), tarjetas de totales `USD` / `VES` y tabla por método de pago, más las tablas reales de últimos movimientos de inventario, ventas recientes (con modal de comprobante y anulación) y alertas de stock bajo.

## 3. Riesgos y Mitigaciones
- **Concurrencia en stock durante ventas simultáneas:** Mitigado reutilizando `InventoryService.applyMovement(...)` que ya ejecuta `findWithLockByProductId` (bloqueo pesimista `PESSIMISTIC_WRITE`) dentro de `@Transactional`.
- **Diferencias de centavos al pagar en VES:** Mitigado usando `BigDecimal` con `HALF_UP` y tolerancia controlada de `0.01` USD únicamente en la verificación de cobertura total.
- **Impresión contaminada por el layout de la app:** Mitigado con contenedor dedicado `.printable-receipt` y reglas explícitas `@media print` en `frontend/src/styles.css`.
- **Acoplamiento con `customers` (Slice 6):** Mitigado dejando `sales.customer_id` como `BIGINT NULL` en `V5` y agregando la FK cuando se cree `customers` en `V6`.
