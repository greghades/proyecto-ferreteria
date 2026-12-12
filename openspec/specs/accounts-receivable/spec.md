# accounts-receivable Specification

## Purpose
Define el registro de ventas a crédito (`CREDIT`) en moneda única estricta (`USD` o `VES`), la generación de `accounts_receivable`, los abonos parciales/totales (`customer_payments`) sin mezcla de monedas y el control de anulación de ventas a crédito.

## Requirements

### Requirement: Registro de venta a crédito (CREDIT) en moneda única estricta
El sistema SHALL permitir a `ADMIN` y `OPERATOR` registrar ventas a crédito (`paymentCondition = 'CREDIT'`) mediante `POST /api/sales`, exigiendo un `customerId` activo, una moneda única fija (`currency = 'USD'` o `currency = 'VES'`, prohibiendo `'MIXED'`) y prohibiendo `sale_payments` iniciales. El sistema SHALL aplicar `offer_price_usd` únicamente si `currency = 'USD'`, descontar inventario atómicamente vía `InventoryService.applyMovement(..., EXIT, SALE, sale.id, ...)` y generar una cuenta por cobrar (`accounts_receivable`) en estado `UNPAID` con `original_amount = outstanding_amount` en la moneda elegida.

#### Scenario: Venta a crédito en USD genera cuenta por cobrar UNPAID y descuenta stock
- **WHEN** un `OPERATOR` registra una venta `CREDIT` para un cliente activo con `currency = 'USD'` y 2 unidades de un producto con `sale_price = 16.9000` y `offer_price_usd = 15.0000`
- **THEN** el sistema responde `201 Created`, descuenta `2.0000` de `product_stock`, persiste `sales` con `payment_condition = 'CREDIT'`, `currency = 'USD'`, `total_amount_usd = 30.0000`, y crea una fila en `accounts_receivable` con `currency = 'USD'`, `original_amount = 30.0000`, `outstanding_amount = 30.0000` y `status = 'UNPAID'`

#### Scenario: Rechazo de venta a crédito sin cliente o con moneda MIXED
- **WHEN** un usuario intenta registrar una venta `CREDIT` sin `customerId`, con `currency = 'MIXED'`, o enviando `payments` en `POST /api/sales`
- **THEN** el sistema rechaza la operación con `400 Bad Request` y no modifica `product_stock` ni crea registros en `sales` ni `accounts_receivable`

### Requirement: Abonos parciales o totales a Cuentas por Cobrar en moneda única
El sistema SHALL exponer `GET /api/accounts-receivable`, `GET /api/accounts-receivable/{id}` y `POST /api/accounts-receivable/{id}/payments` para `ADMIN` y `OPERATOR`. Al registrar un abono en `customer_payments`, el sistema SHALL validar que la moneda del `paymentMethodId` coincida estrictamente con `accounts_receivable.currency`, que `0 < amount <= outstanding_amount`, actualizar `outstanding_amount` y el estado (`PARTIALLY_PAID` o `PAID`), guardar `exchange_rate_value` y `amount_reference_usd` históricos, y registrar el abono en `audit_logs` sin alterar el inventario.

#### Scenario: Abono parcial y liquidación total en la misma moneda de la deuda
- **WHEN** una cuenta por cobrar en `VES` tiene `outstanding_amount = 1200.0000` y un `OPERATOR` registra un abono de `500.0000` VES en `Punto de Venta`, y luego otro abono de `700.0000` VES en `Transferencia VES`
- **THEN** el primer abono deja `outstanding_amount = 700.0000` y `status = 'PARTIALLY_PAID'`; el segundo abono deja `outstanding_amount = 0.0000` y `status = 'PAID'`, ambos registrados en `customer_payments` y `audit_logs`

#### Scenario: Bloqueo estricto de mezcla de monedas en abonos de CxC
- **WHEN** un usuario intenta abonar con un método en `USD` (`Efectivo USD`) a una cuenta por cobrar cuya moneda es `VES`, o viceversa
- **THEN** el sistema rechaza el abono con `400 Bad Request` indicando incompatibilidad de moneda y mantiene intacto el saldo pendiente

#### Scenario: Rechazo de abono que supera el saldo pendiente o sobre cuenta ya pagada/anulada
- **WHEN** un usuario envía un `amount` mayor que `outstanding_amount` o intenta abonar a una cuenta en estado `PAID` o `CANCELLED`
- **THEN** el sistema rechaza la operación con `400 Bad Request`

### Requirement: Anulación de venta a crédito condicionada a ausencia de abonos
Al invocar `POST /api/sales/{id}/cancel` (`ADMIN` exclusivo) sobre una venta `CREDIT`, el sistema SHALL rechazar la anulación con `400 Bad Request` si la cuenta por cobrar asociada tiene abonos registrados (`PARTIALLY_PAID`, `PAID` o filas en `customer_payments`). Si está en estado `UNPAID` sin abonos, el sistema SHALL marcar tanto `sales` como `accounts_receivable` en estado `CANCELLED` y devolver el stock al inventario.

#### Scenario: Bloqueo de anulación de venta a crédito con abonos previos
- **WHEN** un `ADMIN` intenta anular una venta `CREDIT` cuya cuenta por cobrar tiene al menos un abono en `customer_payments`
- **THEN** el sistema rechaza la solicitud con `400 Bad Request` indicando que existen abonos registrados y mantiene intactos la venta, la CxC y el inventario
