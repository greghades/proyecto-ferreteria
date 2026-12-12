# cash-daily-summary Specification

## Purpose
Define el Resumen Diario de Caja para el cuadre financiero por fecha, moneda (`USD`/`VES`) y método de pago sobre snapshots históricos inmutables, restringido exclusivamente al rol `ADMIN`.

## Requirements

### Requirement: Resumen Diario de Caja consolidado por moneda y método de pago (solo ADMIN)
El sistema SHALL exponer `GET /api/cash-summary` (parámetro opcional `date=YYYY-MM-DD`, por defecto la fecha actual del servidor) exclusivamente para el rol `ADMIN`. El resumen SHALL consolidar únicamente las ventas en estado `CONFIRMED` de la fecha solicitada (excluyendo `CANCELLED` de los ingresos, pero reportando el conteo de anuladas) y desglosar tanto los cobros de ventas de contado (`sale_payments`) como las cobranzas de Cuentas por Cobrar (`customer_payments` cuya cuenta no esté `CANCELLED`) realizadas en esa fecha, por moneda (`USD` y `VES`) y por cada método de pago activo (`Zelle`, `Binance`, `Efectivo USD`, `Punto de Venta`, `Transferencia VES`, `Efectivo VES`), utilizando exclusivamente los snapshots históricos persistidos.

#### Scenario: ADMIN consulta el Resumen Diario de Caja con ventas confirmadas y anuladas
- **WHEN** un `ADMIN` consulta `GET /api/cash-summary?date=2026-12-11` habiendo en esa fecha 2 ventas `CONFIRMED` (una 100% USD en `Zelle` y una `MIXED` en `Efectivo USD` + `Punto de Venta`) y 1 venta `CANCELLED`
- **THEN** el sistema responde `200 OK` con `confirmedSalesCount = 2`, `cancelledSalesCount = 1`, totales históricos de ventas del día en `USD` y `VES`, totales cobrados en `USD` y `VES`, y el arreglo `byPaymentMethod` mostrando el monto original, equivalente en USD y número de operaciones para cada método sin incluir la venta anulada

#### Scenario: Inmutabilidad del Resumen Diario de Caja ante cambios de tasa posteriores
- **WHEN** se modifica la tasa de cambio vigente después de registradas las ventas del día y el `ADMIN` vuelve a consultar `GET /api/cash-summary` para esa fecha
- **THEN** los totales en `USD`, en `VES` y por método de pago permanecen exactamente iguales a los registrados con las tasas históricas de cada venta

#### Scenario: Bloqueo de acceso para OPERATOR
- **WHEN** un `OPERATOR` invoca `GET /api/cash-summary`
- **THEN** el sistema responde `403 Forbidden`

#### Scenario: ADMIN consulta el Resumen Diario de Caja incluyendo cobranzas de CxC
- **WHEN** en la fecha `2026-12-11` existe una venta `CONFIRMED` de contado por `100.0000` USD en `Efectivo USD` y un abono de CxC (`customer_payments`) por `600.0000` VES en `Punto de Venta` (tasa `60.0000`)
- **THEN** el sistema responde `200 OK` consolidando ambos ingresos en `totalCollectedUsd` (`100.0000`), `totalCollectedVes` (`600.0000`), `totalCollectedReferenceUsd` (`110.0000`), `byPaymentMethod` y reportando `collectionsCount = 1`
