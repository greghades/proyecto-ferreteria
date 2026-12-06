# Propuesta: 02a-oferta-divisas-solo-usd (Regla de Oferta Exclusiva en Divisas y Visualización en Catálogo)

## Por qué
En la implementación actual de `02-catalogo-buscador` (`frontend/src/routes/catalogo.tsx` y `ProductService.java`), cuando un producto tiene configurado `offer_price_usd` (por ejemplo, precio regular `$16.90` y oferta `$15.00`):
1. La tabla del catálogo tacha el precio regular (`$16.90`) y muestra `$15.00` en la columna **Precio USD**.
2. La columna **Precio VES** se calcula usando `offerPriceVes` (`$15.00 × tasa`), rebajando indebidamente el precio en bolívares.

Esto contradice la regla real del negocio:
- La oferta (`offer_price_usd`) **solo aplica cuando el cliente paga la totalidad de la compra en divisas (100% USD)**.
- El **precio en bolívares (VES)** debe mantenerse siempre calculado sobre el **precio regular fijado por el Administrador (`sale_price`)** a tasa vigente, nunca sobre la oferta en divisas.
- En el catálogo, la columna **Precio USD** debe mostrar el **precio fijado sin descuento (`sale_price`)**, y la oferta debe mostrarse en una **columna dedicada** (por ejemplo, `Oferta USD`), manteniendo visible cuándo existe una oferta en divisas.

## Qué cambia
1. **Verificación y respaldo en el Modelo de Datos (`docs/context/02-modelo-datos.md` y `V2__init_catalog.sql`):**
   - No requiere nueva migración SQL de tablas: `products` ya separa `sale_price NUMERIC(14,4)` (precio regular base USD a tasa BCV) de `offer_price_usd NUMERIC(14,4) NULL` (precio especial opcional en divisas).
   - Para el futuro POS (`05-pos-contado-caja`), `sales.currency` (`'USD' | 'VES' | 'MIXED'`) y `sale_items` (`catalog_unit_price`, `negotiated_unit_price`) ya respaldan aplicar `offer_price_usd` únicamente cuando la venta se cobre 100% en `'USD'`.
2. **Backend (`catalog/`):**
   - Eliminar `offerPriceVes` de `ProductResponse` (y de `ProductService.toResponse`), ya que no existe precio de oferta en bolívares.
   - Validar en `ProductPricingCalculator` / `ProductService` que si `offerPriceUsd` se envía junto a `salePrice > 0`, `offerPriceUsd` sea estrictamente menor que `salePrice` (`400 Bad Request` si `offerPriceUsd >= salePrice` cuando `salePrice > 0`).
3. **Frontend (`frontend/src/services/api.ts`, `frontend/src/routes/catalogo.tsx`):**
   - Eliminar `offerPriceVes` de `ProductDto`.
   - En la tabla de `/catalogo`:
     - **Precio USD:** mostrar siempre `salePrice` (precio fijado por el Admin, sin tachado ni reemplazo por `offerPriceUsd`).
     - **Precio VES:** calcular y mostrar siempre `salePriceVes` (`salePrice × tasa`), sin usar `offerPriceUsd`.
     - **Nueva columna `Oferta USD`:** mostrar `offerPriceUsd` cuando exista (ej. `$15.00`) o `—` si no tiene oferta, manteniendo el badge `Oferta $` (o tooltip aclaratorio `"Solo pago 100% en divisas"`).
   - En `ProductDialog`, mantener el resumen de `Precio final USD` y `Precio final VES` basado en `salePrice`, y mostrar una nota clara junto al campo de oferta indicando que aplica solo para pagos totales en divisas.
4. **Documentación y Regla para POS (`docs/context/01-reglas-negocio.md` y spec `pos-currency-offer`):**
   - Formalizar que el descuento por oferta en divisas (`offer_price_usd`) aplica exclusivamente cuando la totalidad del pago es en divisas (`currency = 'USD'`). En pagos en `VES` o pagos mixtos (`MIXED`, ej. parte USD y parte VES), el producto se cobra al `sale_price` regular.

## Capacidades (Specs)
### Capacidades modificadas
- `catalog-products-pricing`: Eliminación de `offerPriceVes` en la respuesta del catálogo y validación de `offerPriceUsd < salePrice` cuando `salePrice > 0`.
- `ui-catalog-search`: La tabla de `/catalogo` conserva `Precio USD` y `Precio VES` basados en `salePrice` y agrega la columna `Oferta USD`.

### Capacidades nuevas
- `pos-currency-offer`: Regla contractual de cobro para el POS (`05-pos-contado-caja`) que restringe `offer_price_usd` únicamente a ventas pagadas 100% en divisas (`USD`).

## Fuera de Alcance
- Implementación del módulo POS (`05-pos-contado-caja`), que se ejecutará en su propio slice respetando la spec `pos-currency-offer`.
- Cambios en tablas de inventario (`03-inventario-movimientos`) o importación Excel (`04-importacion-excel`).

## Impacto
- **Base de datos:** Sin cambios de esquema (respaldado por `V2__init_catalog.sql` y `docs/context/02-modelo-datos.md`).
- **Backend:** Ajuste menor en `ProductResponse`, `ProductService`, `ProductPricingCalculator` y `CatalogIntegrationTest`.
- **Frontend:** Ajuste en `frontend/src/services/api.ts`, `frontend/src/routes/catalogo.tsx` y `frontend/src/test/catalog.test.tsx`.
- **Documentación:** Aclaración en `docs/context/01-reglas-negocio.md` si aplica al archivar.
