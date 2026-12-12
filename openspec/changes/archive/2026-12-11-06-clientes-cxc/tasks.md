# Tareas de Implementación: 06-clientes-cxc

> Orden obligatorio según `AGENTS.md`: **Migración Flyway → Backend + Tests → Conexión Frontend (`frontend/`)**.

## 1. Migración Flyway de Clientes y Cuentas por Cobrar

- [x] 1.1 Crear `backend/src/main/resources/db/migration/V6__init_customers_and_ar.sql` con:
  - Tabla `customers` (`id`, `name`, `document_id`, `phone`, `email`, `address`, `notes`, `is_active`, `created_at`, `updated_at`).
  - FK `sales.customer_id -> customers(id)` y constraint `CHECK (payment_condition = 'CASH' OR customer_id IS NOT NULL)`.
  - Tabla `accounts_receivable` (`sale_id UNIQUE`, `customer_id`, `currency IN ('USD', 'VES')`, `original_amount`, `outstanding_amount`, `original_amount_usd`, `outstanding_amount_usd`, `due_date`, `status IN ('UNPAID', 'PARTIALLY_PAID', 'PAID', 'CANCELLED')`, `created_at`) con constraints `CHECK`.
  - Tabla `customer_payments` (`accounts_receivable_id`, `payment_method_id`, `exchange_rate_id`, `user_id`, `currency IN ('USD', 'VES')`, `amount > 0`, `exchange_rate_value > 0`, `amount_reference_usd > 0`, `paid_at`, `reference`) e índices operativos compatibles con PostgreSQL 16 y H2 (`MODE=PostgreSQL`).

## 2. Backend: Clientes, Ventas a Crédito en Moneda Única, Abonos CxC, Resumen de Caja y Tests

- [x] 2.1 Crear en `com.ferreteriavm.api.customer` la entidad `Customer`, `CustomerRepository`, DTOs (`CustomerRequest`, `CustomerResponse`, `CustomerStatusRequest`), `CustomerService` (con auditoría en `audit_logs`) y `CustomerController` (`GET /api/customers`, `POST /api/customers`, `PUT /api/customers/{id}`, `PATCH /api/customers/{id}/status`) accesible para `ADMIN` y `OPERATOR` (desactivación/reactivación controlada según RBAC).
- [x] 2.2 Crear en `com.ferreteriavm.api.ar` el enum `AccountReceivableStatus`, entidades `AccountReceivable` y `CustomerPayment`, repositorios (`AccountReceivableRepository`, `CustomerPaymentRepository`) y DTOs (`AccountReceivableSummaryResponse`, `AccountReceivableDetailResponse`, `CustomerPaymentResponse`, `RegisterCustomerPaymentRequest`).
- [x] 2.3 Extender `CreateSaleRequest`, `SaleSummaryResponse`, `SaleDetailResponse` y `SaleService` en `com.ferreteriavm.api.sales` para soportar `paymentCondition = 'CREDIT'` con `customerId` obligatorio, moneda única estricta (`USD` o `VES`, bloqueando `MIXED` y `payments` iniciales), aplicación de `offer_price_usd` solo en `USD`, creación automática de `AccountReceivable` (`UNPAID`), y bloqueo de anulación (`POST /api/sales/{id}/cancel`) cuando la CxC tenga abonos registrados (anulando la CxC si está `UNPAID`).
- [x] 2.4 Implementar `AccountReceivableService` y `AccountReceivableController` (`/api/accounts-receivable`, `/api/accounts-receivable/{id}`, `/api/accounts-receivable/{id}/payments`) para `ADMIN` y `OPERATOR`, validando coincidencia estricta de moneda entre el método de pago y la deuda, monto `0 < amount <= outstandingAmount`, actualización de estado (`PARTIALLY_PAID` / `PAID`), cálculo histórico con `BigDecimal` y auditoría en `audit_logs`.
- [x] 2.5 Ampliar `CashSummaryService` y `CashDailySummaryResponse` para consolidar también los abonos `customer_payments` cobrados en la fecha solicitada dentro de los totales por moneda y por método de pago (exponiendo `collectionsCount`, `collectionsCollectedUsd`, `collectionsCollectedVes`).
- [ ] 2.6 Escribir `backend/src/test/java/com/ferreteriavm/api/AccountsReceivableIntegrationTest.java` cubriendo: CRUD clientes (`ADMIN`/`OPERATOR`), venta `CREDIT` en `USD` con oferta y en `VES` sin oferta, rechazo de `CREDIT` sin cliente / con `MIXED` / con pagos iniciales, abonos parciales y liquidación total en moneda única, bloqueo estricto de mezcla de monedas en abonos, rechazo de abono mayor al saldo o sobre deuda pagada, bloqueo de anulación de venta con abonos y anulación exitosa sin abonos restaurando stock, e inclusión de cobranzas en `GET /api/cash-summary`; verificar `mvn test` al 100%.

## 3. Frontend: Modo Crédito en POS, Vista `/cobrar` (CxC + Clientes) y Tests

- [x] 3.1 Ampliar `frontend/src/services/api.ts` con tipos y funciones para clientes (`fetchCustomers`, `createCustomer`, `updateCustomer`, `updateCustomerStatus`) y Cuentas por Cobrar (`fetchAccountsReceivable`, `fetchAccountReceivableDetail`, `registerCustomerPayment`), actualizando también `CreateSalePayload`, `SaleSummaryDto`, `SaleDetailDto` y `CashDailySummaryDto`; actualizar `SaleReceiptDialog.tsx` para mostrar condición `Crédito` y datos del cliente cuando aplique.
- [x] 3.2 Actualizar `frontend/src/components/app/AppShell.tsx` agregando el enlace `x cobrar` (`/cobrar`) accesible para `ADMIN` y `OPERATOR`.
- [x] 3.3 Actualizar `frontend/src/routes/pos.tsx` para soportar selector **Contado (`CASH`)** vs. **Crédito (`CREDIT`)**: al elegir **Crédito**, ocultar pagos mixtos, exigir selección (o creación rápida) de cliente, exigir moneda única fija (`USD` o `VES`), permitir fecha de vencimiento opcional y aplicar `offer_price_usd` solo si la moneda es `USD`.
- [x] 3.4 Crear `frontend/src/routes/cobrar.tsx` conectada a la API real con pestañas **Cuentas por Cobrar** (KPIs, filtros por estado/moneda/vencidas/búsqueda, tabla y modal de detalle + abono con métodos filtrados estrictamente a la moneda de la deuda) y **Clientes** (buscador, creación y edición).
- [x] 3.5 Crear `frontend/src/test/cobrar.test.tsx` y ampliar `frontend/src/test/pos.test.tsx` cubriendo: venta a crédito en moneda única en `/pos`, listado de CxC, filtrado estricto de métodos de pago por moneda en abonos, registro de abono parcial/total y creación/edición de clientes; ejecutar `npx tsc --noEmit`, `npm test` y `npm run build` sin errores.

## Workflow follow-up

- Al concluir y verificar todas las pruebas de backend y el build de frontend en la fase `apply`, archivar el cambio con OpenSpec (`archive`), sincronizar `openspec/specs/` y marcar `06-clientes-cxc` como `Completado` en `docs/mvp-backlog.md`.
