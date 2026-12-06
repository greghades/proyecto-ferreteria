# Diseño Técnico: 02a-oferta-divisas-solo-usd

## 1. Verificación contra el Modelo de Datos (`docs/context/02-modelo-datos.md`)
Se verifica que el modelo relacional PostgreSQL actual respalda completamente esta decisión sin requerir nuevas tablas ni migraciones destructivas:

1. **Tabla `products` (`V2__init_catalog.sql`):**
   - `sale_price NUMERIC(14,4) DEFAULT 0`: almacena el precio regular fijado por el Administrador (calculado por margen o ingresado manualmente). Es la **única base** para el precio en bolívares (`sale_price * rate_ves_per_usd`).
   - `offer_price_usd NUMERIC(14,4) NULL CHECK (offer_price_usd IS NULL OR offer_price_usd > 0)`: almacena el precio especial opcional exclusivo para pagos totales en divisas. No existe columna `offer_price_ves` en PostgreSQL.
2. **Tablas de Ventas (`sales` y `sale_items`, Slice 5 `05-pos-contado-caja`):**
   - `sales.currency` (`'USD' | 'VES' | 'MIXED'`) permite distinguir en backend y auditoría si una venta de contado fue pagada 100% en divisas (`'USD'`) o si involucró bolívares (`'VES'` o `'MIXED'`).
   - `sale_items.catalog_unit_price` conserva el precio regular (`sale_price`) y `sale_items.negotiated_unit_price` registra el precio efectivamente cobrado cuando aplica `offer_price_usd` (solo si `sales.currency = 'USD'`) o una negociación autorizada por `ADMIN` (`authorized_by_user_id`).

## 2. Decisiones en Backend (`com.ferreteriavm.api.catalog`)
1. **`ProductResponse.java` y `ProductService.java`:**
   - Eliminar el campo derivado `offerPriceVes` de `ProductResponse` para alinear el contrato REST con el modelo de datos y evitar que cualquier cliente muestre o cobre una "oferta en bolívares".
   - `salePriceVes` continúa calculándose exclusivamente como `pricingCalculator.toVes(product.getSalePrice(), rateVesPerUsd)`.
2. **`ProductPricingCalculator.java`:**
   - Mantener validación `offerPriceUsd > 0`.
   - Agregar validación: si `salePrice.compareTo(BigDecimal.ZERO) > 0` y `offerPriceUsd != null && offerPriceUsd.compareTo(salePrice) >= 0`, lanzar `BusinessException` (`400 Bad Request`: `"El precio de oferta en divisas debe ser menor al precio de venta regular"`).

## 3. Decisiones en Frontend (`frontend/`)
1. **`frontend/src/services/api.ts`:**
   - Eliminar `offerPriceVes` de la interfaz `ProductDto`.
2. **`frontend/src/routes/catalogo.tsx`:**
   - En la tabla de productos:
     - Columna **Precio USD**: renderizar siempre `fmtUsd(p.salePrice)` (sin tachado ni sustitución por `offerPriceUsd`).
     - Columna **Oferta USD** *(nueva, ubicada junto a Precio USD)*: renderizar `fmtUsd(p.offerPriceUsd)` en tono esmeralda cuando `p.offerPriceUsd !== null` (o `"—"` cuando sea `null`).
     - Columna **Precio VES**: renderizar siempre `fmtVes(p.salePriceVes ?? p.salePrice * currentRate)`.
     - Ajustar `colSpan` del estado de carga/vacío (+1 columna tanto para `ADMIN` como para `OPERATOR`).
   - En `ProductDialog`:
     - Añadir texto auxiliar bajo `Activar Oferta $`: `"Aplica únicamente cuando el cliente paga el 100% en divisas (USD). No modifica el precio en Bs."`
3. **Pruebas (`CatalogIntegrationTest.java` y `frontend/src/test/catalog.test.tsx`):**
   - Actualizar aserciones para verificar que `offerPriceVes` no se expone, que `offerPriceUsd >= salePrice` retorna `400 Bad Request`, y que en `/catalogo` `Precio USD` y `Precio VES` mantienen el valor regular mientras `Oferta USD` muestra el precio promocional en divisas.
