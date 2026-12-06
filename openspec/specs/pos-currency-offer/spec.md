# pos-currency-offer Specification

## Purpose
Define la regla de cobro para productos con precio de oferta en divisas (`offer_price_usd`) en el Punto de Venta (`POS`), asegurando que el descuento aplique únicamente cuando la totalidad de la venta se cobra en divisas (`USD`) y nunca altere el precio regular ni el cálculo en bolívares (`VES`).

## Requirements

### Requirement: Aplicación de oferta en divisas exclusivamente por pago total en USD
El sistema SHALL aplicar o sugerir `offer_price_usd` en el Punto de Venta (`CASH`) únicamente cuando la totalidad de la venta se cobre en divisas (`sales.currency = 'USD'`). Si el cobro se realiza en bolívares (`VES`) o mediante pagos mixtos (`MIXED`, combinando divisas y bolívares), cada producto se cobrará obligatoriamente al precio regular fijado (`sale_price`) o su equivalente en bolívares a tasa BCV vigente.

#### Scenario: Venta de contado cobrada 100% en divisas (USD)
- **WHEN** el usuario registra una venta `CASH` pagada en su totalidad con métodos en moneda `USD` (`Zelle`, `Binance` o `Efectivo USD`) para un producto con `sale_price = 16.90` y `offer_price_usd = 15.00`
- **THEN** el sistema aplica `15.00` USD como precio unitario del ítem

#### Scenario: Venta de contado en bolívares (VES) o pago mixto (USD + VES)
- **WHEN** el usuario registra una venta `CASH` pagada en `VES` o con pago mixto (`MIXED`, por ejemplo parte en `Efectivo USD` y parte en `Punto de Venta`) para el mismo producto
- **THEN** el sistema **no aplica** `offer_price_usd` y cobra el producto con base en el precio regular `sale_price = 16.90` USD (y su equivalente en `VES` a tasa vigente)
