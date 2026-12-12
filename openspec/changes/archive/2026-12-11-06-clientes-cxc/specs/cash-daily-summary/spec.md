# cash-daily-summary Specification (Delta)

## MODIFIED Requirements

### Requirement: Resumen Diario de Caja consolidado por moneda y método de pago (solo ADMIN)
El sistema SHALL exponer `GET /api/cash-summary` (parámetro opcional `date=YYYY-MM-DD`, por defecto la fecha actual del servidor) exclusivamente para el rol `ADMIN`. El resumen SHALL consolidar únicamente las ventas en estado `CONFIRMED` de la fecha solicitada (excluyendo `CANCELLED` de los ingresos, pero reportando el conteo de anuladas) y desglosar tanto los cobros de ventas de contado (`sale_payments`) como las cobranzas de Cuentas por Cobrar (`customer_payments` cuya cuenta no esté `CANCELLED`) realizadas en esa fecha, por moneda (`USD` y `VES`) y por cada método de pago activo (`Zelle`, `Binance`, `Efectivo USD`, `Punto de Venta`, `Transferencia VES`, `Efectivo VES`), utilizando exclusivamente los snapshots históricos persistidos.

#### Scenario: ADMIN consulta el Resumen Diario de Caja incluyendo cobranzas de CxC
- **WHEN** en la fecha `2026-12-11` existe una venta `CONFIRMED` de contado por `100.0000` USD en `Efectivo USD` y un abono de CxC (`customer_payments`) por `600.0000` VES en `Punto de Venta` (tasa `60.0000`)
- **THEN** el sistema responde `200 OK` consolidando ambos ingresos en `totalCollectedUsd` (`100.0000`), `totalCollectedVes` (`600.0000`), `totalCollectedReferenceUsd` (`110.0000`), `byPaymentMethod` y reportando `collectionsCount = 1`
