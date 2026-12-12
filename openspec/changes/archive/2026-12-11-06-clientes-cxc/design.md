# Diseño Técnico: 06-clientes-cxc

## 1. Contexto y Alcance
Este diseño implementa el **Slice 6 (`06-clientes-cxc`)** sobre el núcleo de ventas POS creado en el Slice 5:
- **Backend:** Spring Boot (`com.ferreteriavm.api`), Flyway (`V1`–`V5` ya aplicados), `SaleService`, `CashSummaryService`, `InventoryService.applyMovement(...)`, `ExchangeRateService` / `ExchangeRateRepository`, `PaymentMethodRepository` y `AuditService`.
- **Frontend:** React + Vite + TanStack Router + TanStack Query + Tailwind CSS (`frontend/src/routes/pos.tsx`, `frontend/src/routes/cobrar.tsx`, `frontend/src/components/app/AppShell.tsx`, `frontend/src/services/api.ts`).

## 2. Decisiones de Diseño Clave

### 2.1 Esquema de Base de Datos (`V6__init_customers_and_ar.sql`)
- **Tabla `customers`:**
  - `id BIGSERIAL PRIMARY KEY`
  - `name VARCHAR(160) NOT NULL`
  - `document_id VARCHAR(32) NULL` *(Cédula / RIF opcional, sin restricción única obligatoria para no bloquear mostrador, pero indexado)*
  - `phone VARCHAR(40) NULL`
  - `email VARCHAR(120) NULL`
  - `address VARCHAR(300) NULL`
  - `notes VARCHAR(500) NULL`
  - `is_active BOOLEAN NOT NULL DEFAULT TRUE`
  - `created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
  - `updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
- **Actualización de `sales`:**
  - `ALTER TABLE sales ADD CONSTRAINT fk_sales_customer FOREIGN KEY (customer_id) REFERENCES customers (id);`
  - `ALTER TABLE sales ADD CONSTRAINT chk_sales_credit_requires_customer CHECK (payment_condition = 'CASH' OR customer_id IS NOT NULL);`
  - `CREATE INDEX idx_sales_customer ON sales (customer_id);`
- **Tabla `accounts_receivable`:**
  - `id BIGSERIAL PRIMARY KEY`
  - `sale_id BIGINT NOT NULL UNIQUE REFERENCES sales (id)`
  - `customer_id BIGINT NOT NULL REFERENCES customers (id)`
  - `currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES'))` *(moneda única estricta)*
  - `original_amount NUMERIC(14, 4) NOT NULL CHECK (original_amount > 0)` *(en la moneda de la deuda: USD o VES)*
  - `outstanding_amount NUMERIC(14, 4) NOT NULL CHECK (outstanding_amount >= 0 AND outstanding_amount <= original_amount)`
  - `original_amount_usd NUMERIC(14, 4) NOT NULL CHECK (original_amount_usd > 0)`
  - `outstanding_amount_usd NUMERIC(14, 4) NOT NULL CHECK (outstanding_amount_usd >= 0)`
  - `due_date DATE NULL`
  - `status VARCHAR(20) NOT NULL CHECK (status IN ('UNPAID', 'PARTIALLY_PAID', 'PAID', 'CANCELLED'))`
  - `created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
- **Tabla `customer_payments`:**
  - `id BIGSERIAL PRIMARY KEY`
  - `accounts_receivable_id BIGINT NOT NULL REFERENCES accounts_receivable (id)`
  - `payment_method_id BIGINT NOT NULL REFERENCES payment_methods (id)`
  - `exchange_rate_id BIGINT NOT NULL REFERENCES exchange_rates (id)`
  - `user_id BIGINT NOT NULL REFERENCES users (id)`
  - `currency VARCHAR(3) NOT NULL CHECK (currency IN ('USD', 'VES'))`
  - `amount NUMERIC(14, 4) NOT NULL CHECK (amount > 0)`
  - `exchange_rate_value NUMERIC(14, 4) NOT NULL CHECK (exchange_rate_value > 0)`
  - `amount_reference_usd NUMERIC(14, 4) NOT NULL CHECK (amount_reference_usd > 0)`
  - `paid_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
  - `reference VARCHAR(120) NULL`
- **Índices:** `idx_customers_name (name)`, `idx_ar_customer_status (customer_id, status)`, `idx_ar_status_due_date (status, due_date)`, `idx_customer_payments_ar (accounts_receivable_id, paid_at DESC)`, `idx_customer_payments_paid_at (paid_at DESC)`.

### 2.2 Reglas de Negocio y Precisión (`BigDecimal`, escala 4, `RoundingMode.HALF_UP`)
1. **Extensión de `POST /api/sales` (`CreateSaleRequest`):**
   - Campos nuevos opcionales en `CreateSaleRequest`:
     - `paymentCondition`: `PaymentCondition` (`CASH` por defecto cuando es `null` para mantener 100% compatibilidad con Slice 5).
     - `customerId`: `Long` (opcional en `CASH`, obligatorio en `CREDIT`).
     - `currency`: `SaleCurrency` (opcional en `CASH` porque se deriva de `payments`; obligatorio en `CREDIT` y restringido a `USD` o `VES`).
     - `dueDate`: `LocalDate` (opcional, usado en `CREDIT`).
   - **Validaciones en `CASH`:** Si `payments` está vacío → `BusinessException("Debe registrar al menos un pago")`. Si viene `customerId != null`, asociar el cliente validando que exista y esté activo.
   - **Validaciones en `CREDIT`:**
     - `customerId == null` → `BusinessException("Debe seleccionar un cliente para ventas a crédito")`.
     - Cliente debe existir y estar activo (`isActive == true`).
     - `currency == null || currency == SaleCurrency.MIXED` → `BusinessException("Las ventas a crédito deben registrarse en moneda única (USD o VES)")`.
     - `payments != null && !payments.isEmpty()` → `BusinessException("Las ventas a crédito no reciben pagos mixtos iniciales; registre los abonos en Cuentas por Cobrar")`.
     - Precio oferta: si `currency == SaleCurrency.USD` y `product.offerPriceUsd != null` → aplica `offerPriceUsd`; si `currency == SaleCurrency.VES` → aplica `salePrice` regular.
     - Al guardar `Sale`, crear `AccountReceivable`:
       - `originalAmount = (currency == USD) ? totalAmountUsd : totalVes`
       - `outstandingAmount = originalAmount`
       - `originalAmountUsd = totalAmountUsd`
       - `outstandingAmountUsd = totalAmountUsd`
       - `status = AccountReceivableStatus.UNPAID`
2. **Anulación de venta (`POST /api/sales/{id}/cancel`, exclusivo `ADMIN`):**
   - Si la venta es `CREDIT`, buscar su `AccountReceivable`:
     - Si `status == PARTIALLY_PAID || status == PAID` o existen filas en `customer_payments` → `BusinessException("No se puede anular una venta a crédito que ya tiene abonos registrados")`.
     - Si está `UNPAID`, marcar `ar.cancel()` (`status = CANCELLED`, `outstandingAmount = 0`, `outstandingAmountUsd = 0`) en la misma transacción en que se anula la venta y se devuelve el stock.
3. **Abonos a Cuentas por Cobrar (`POST /api/accounts-receivable/{id}/payments`, `ADMIN` y `OPERATOR`):**
   - Bloqueo/validación sobre `AccountReceivable`: no puede estar `PAID` ni `CANCELLED`.
   - Validar `PaymentMethod` activo y que `paymentMethod.currency.equals(ar.currency)` (si difiere → `BusinessException("Moneda incompatible: la cuenta por cobrar es en " + ar.currency + " y el método seleccionado es en " + pm.currency)`).
   - Validar `amount > 0` y `amount <= ar.outstandingAmount` (con escala 4; si excede → `BusinessException("El abono supera el saldo pendiente")`).
   - Obtener tasa vigente `exchangeRate`:
     - `amountReferenceUsd = (currency == USD) ? amount : amount.divide(rate, 4, HALF_UP)`.
   - Actualizar `ar`:
     - `newOutstanding = ar.outstandingAmount.subtract(amount).setScale(4, HALF_UP)`.
     - Si `newOutstanding.compareTo(BigDecimal.ZERO) == 0`: `outstandingAmount = 0.0000`, `outstandingAmountUsd = 0.0000`, `status = PAID`.
     - Si `newOutstanding > 0`: `outstandingAmount = newOutstanding`, `outstandingAmountUsd = (currency == USD) ? newOutstanding : ar.outstandingAmountUsd.subtract(amountReferenceUsd).max(BigDecimal.ZERO)` (y si `status == UNPAID` pasa a `PARTIALLY_PAID`).
   - Registrar auditoría en `audit_logs` (`entityType = "ACCOUNT_RECEIVABLE"`, `action = "REGISTER_CUSTOMER_PAYMENT"`).
4. **Resumen Diario de Caja (`CashSummaryService`):**
   - Además de `sale_payments` de ventas `CONFIRMED` del día, consultar `customer_payments` cuya fecha de `paidAt` (en zona horaria del sistema / `LocalDate` de la consulta) corresponda al día `targetDate` y cuya `accounts_receivable.status != CANCELLED`.
   - Sumar estos cobros en `totalCollectedUsd`, `totalCollectedVes`, `totalCollectedReferenceUsd` y en `byPaymentMethod`, y exponer los campos informativos `collectionsCount`, `collectionsCollectedUsd`, `collectionsCollectedVes` en `CashDailySummaryResponse` para distinguir ventas de contado vs. cobranzas CxC sin romper la compatibilidad de los campos existentes.

### 2.3 Endpoints REST y RBAC (`SecurityConfig`)
- `GET /api/customers?q=...&includeInactive=false` (`ADMIN`, `OPERATOR`)
- `POST /api/customers` (`ADMIN`, `OPERATOR`)
- `PUT /api/customers/{id}` (`ADMIN`, `OPERATOR`)
- `PATCH /api/customers/{id}/status` (`ADMIN` exclusivo o `ADMIN`/`OPERATOR` según necesidad — se restringe desactivación/reactivación a `ADMIN` o se permite edición básica a ambos)
- `GET /api/accounts-receivable?q=...&customerId=...&status=...&currency=...&overdueOnly=false` (`ADMIN`, `OPERATOR`)
- `GET /api/accounts-receivable/{id}` (`ADMIN`, `OPERATOR`)
- `POST /api/accounts-receivable/{id}/payments` (`ADMIN`, `OPERATOR`)

### 2.4 Arquitectura Frontend (`/pos`, `/cobrar`, `AppShell.tsx`)
- **`AppShell.tsx`:** Añadir `{ to: "/cobrar", label: "x cobrar", icon: CreditCard, admin: false }` en `nav`.
- **`frontend/src/routes/pos.tsx`:**
  - Selector de condición de pago: `Contado (CASH)` | `Crédito (CREDIT)`.
  - En `CREDIT`:
    - Selector de cliente (con botón `"Nuevo cliente"` rápido inline/modal para no salir del POS).
    - Selector estricto de moneda única: `USD (100% Divisas)` | `VES (100% Bolívares)`.
    - Campo opcional `Fecha de vencimiento`.
    - Ocultar el panel de pagos mixtos y mostrar resumen de deuda a generar en la moneda elegida.
    - Regla de oferta: `usdOfferEligible` es `true` en `CREDIT` únicamente si la moneda elegida es `USD`.
- **`frontend/src/routes/cobrar.tsx`:**
  - Pestaña **Cuentas por Cobrar**: KPIs rápidos (Total pendiente USD, Total pendiente VES, Cuentas vencidas), filtros (`q`, `status`, `currency`, `Solo vencidas`), tabla con cliente, comprobante, fecha/vencimiento, moneda, monto original, saldo pendiente y acciones (`Ver / Abonar`, `Ver comprobante`).
  - Modal de detalle y abono: muestra ítems de la venta original, historial de abonos realizados y formulario de nuevo abono con métodos de pago filtrados **estrictamente** a `accounts_receivable.currency`.
  - Pestaña **Clientes**: buscador, listado de clientes y diálogo para crear/editar cliente.
