# pos-currency-offer Specification

## Purpose
Define la regla de cobro para productos con precio de oferta en divisas (`offer_price_usd`) en el Punto de Venta (`POS`), asegurando que el descuento aplique únicamente cuando la totalidad de la venta se cobra en divisas (`USD`) y nunca altere el precio regular ni el cálculo en bolívares (`VES`).

## Requirements

### Requirement: Aplicación de oferta en divisas exclusivamente por pago total en USD
El sistema SHALL aplicar automáticamente `offer_price_usd` en el Punto de Venta (`CASH`) únicamente cuando la totalidad de la venta se cobre en divisas (`sales.currency = 'USD'`, es decir, todos los pagos en `sale_payments` pertenecen a métodos de pago con moneda `USD`) y la línea no tenga un `negotiatedUnitPriceUsd` fijado por `ADMIN`. Si el cobro se realiza en bolívares (`VES`) o mediante pagos mixtos (`MIXED`, combinando divisas y bolívares), cada producto se cobrará obligatoriamente al precio regular fijado (`sale_price`) o su equivalente en bolívares a la tasa vigente, tanto en el cálculo del carrito POS como en la validación autoritativa del backend (`POST /api/sales`).

#### Scenario: Venta de contado cobrada 100% en divisas (USD)
- **WHEN** el usuario registra una venta `CASH` pagada en su totalidad con métodos en moneda `USD` (`Zelle`, `Binance` o `Efectivo USD`) para un producto con `sale_price = 16.9000` y `offer_price_usd = 15.0000`
- **THEN** el backend aplica `15.0000` USD como precio unitario efectivo del ítem (`catalog_unit_price = 15.0000` o referencia explícita a la oferta aplicada), calcula `total_amount_usd` sobre `15.0000` y guarda `sales.currency = 'USD'`

#### Scenario: Venta de contado en bolívares (VES) o pago mixto (USD + VES)
- **WHEN** el usuario registra una venta `CASH` pagada en `VES` o con pago mixto (`MIXED`, por ejemplo parte en `Efectivo USD` y parte en `Punto de Venta`) para el mismo producto
- **THEN** el backend **no aplica** `offer_price_usd` y cobra el producto con base en el precio regular `sale_price = 16.9000` USD (y su equivalente en `VES` a tasa vigente)

#### Scenario: Recálculo dinámico en el carrito POS al pasar de 100% USD a pago mixto
- **WHEN** en la pantalla `/pos` el cajero agrega un producto con `offer_price_usd = 15.0000` y `sale_price = 16.9000`, registra un primer pago en `Efectivo USD` (mostrando precio oferta `15.0000` USD) y luego agrega un segundo pago en `Punto de Venta` (`VES`)
- **THEN** la interfaz recalcula inmediatamente el carrito al precio regular `16.9000` USD, muestra el aviso de que el precio de oferta aplica solo para pagos 100% USD y actualiza el saldo restante en tiempo real
