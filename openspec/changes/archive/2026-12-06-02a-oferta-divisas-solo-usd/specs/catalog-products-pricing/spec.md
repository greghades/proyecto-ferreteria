# Delta Spec: catalog-products-pricing

## MODIFIED Requirements

### Requirement: Costos a 6 decimales, margen predeterminado del 40%, precio manual y precio oferta USD
El sistema SHALL calcular y almacenar costos y precios usando `BigDecimal` (`NUMERIC(16,6)` para costo base, `NUMERIC(8,4)` para margen %, `NUMERIC(14,4)` para precios), aplicando margen predeterminado `40.0000` %, soportando precio manual sin sobrescribir `markup_pct`, marcando `"Precio pendiente"` cuando `sale_price == 0` y permitiendo `offer_price_usd` opcional exclusivo para pagos en divisas (sin generar precio de oferta en VES).

#### Scenario: Configuración opcional de precio oferta exclusivo en divisas
- **WHEN** un `ADMIN` envía `offerPriceUsd > 0` (ej. `15.0000`) para un producto con `salePrice = 16.9000`
- **THEN** el backend almacena `offerPriceUsd = 15.0000`, devuelve `salePrice = 16.9000` y `salePriceVes` calculado exclusivamente sobre `salePrice` (`16.9000 × tasa`), y **no expone `offerPriceVes`**

#### Scenario: Rechazo de precio oferta inválido o mayor o igual al precio regular
- **WHEN** un `ADMIN` envía `offerPriceUsd <= 0`
- **THEN** el backend responde `400 Bad Request`
- **WHEN** un `ADMIN` envía `offerPriceUsd >= salePrice` para un producto con `salePrice > 0`
- **THEN** el backend responde `400 Bad Request` indicando que la oferta en divisas debe ser menor al precio regular
