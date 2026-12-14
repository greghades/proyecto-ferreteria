# accounts-payable Specification

## Purpose
Define el control de Cuentas por Pagar en moneda única (`USD` o `VES`), abonos parciales/totales a proveedores (`supplier_payments`) y alertas de vencimiento (`overdue` y `dueSoon`), exclusivo para `ADMIN`.

## Requirements

### Requirement: Cuentas por Pagar en moneda única, abonos a proveedores y alertas de vencimiento (solo ADMIN)
El sistema SHALL exponer `GET /api/accounts-payable` (filtros: `q`, `supplierId`, `status`, `currency`, `overdueOnly`, `dueSoonOnly`), `GET /api/accounts-payable/{id}` y `POST /api/accounts-payable/{id}/payments` exclusivamente para `ADMIN`. Al registrar un abono en `supplier_payments`, el sistema SHALL validar coincidencia estricta de moneda (`paymentMethod.currency == accounts_payable.currency`), monto `0 < amount <= outstanding_amount`, actualizar saldo y estado (`PARTIALLY_PAID` / `PAID`) sin alterar el inventario, y calcular las alertas `overdue` (`due_date < hoy`) y `dueSoon` (`hoy <= due_date <= hoy + 7 días`) para cuentas abiertas.

#### Scenario: Abono parcial y liquidación total a proveedor en moneda única
- **WHEN** una cuenta por pagar en `USD` tiene `outstanding_amount = 120.0000` y el `ADMIN` registra un abono de `50.0000` USD en `Zelle` y luego `70.0000` USD en `Efectivo USD`
- **THEN** el primer abono deja `outstanding_amount = 70.0000` y `status = 'PARTIALLY_PAID'`; el segundo deja `outstanding_amount = 0.0000` y `status = 'PAID'`, sin modificar `product_stock`

#### Scenario: Bloqueo de mezcla de monedas en abonos a proveedores
- **WHEN** el `ADMIN` intenta abonar con un método en `VES` a una cuenta por pagar en `USD` (o viceversa)
- **THEN** el sistema rechaza la solicitud con `400 Bad Request` y mantiene intacto el saldo pendiente

#### Scenario: Alertas de vencimiento para cuentas vencidas y próximas a vencer
- **WHEN** existen cuentas por pagar abiertas con `due_date` anterior a hoy y otra con `due_date` dentro de 3 días
- **THEN** `GET /api/accounts-payable` marca la primera con `overdue = true` y la segunda con `dueSoon = true`, permitiendo filtrar por `overdueOnly = true` o `dueSoonOnly = true`
