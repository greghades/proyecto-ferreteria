# Spec Delta: excel-bulk-import

## MODIFIED Requirements

### Requirement: Validación fila por fila, deduplicación estricta y asociación con maestros del esquema
El sistema SHALL clasificar cada fila no vacía en `READY`, `READY_PRICE_PENDING`, `SKIPPED_DUPLICATE` o `ERROR`, prohibiendo sobrescribir productos existentes, asociando categorías y unidades con integridad referencial y aplicando las reglas de `ProductPricingCalculator` y `allows_fraction` (sobre `stock_inicial` y `stock_minimo`) con `BigDecimal` (sin `float`/`double`).

#### Scenario: Omisión de duplicados por código existente o repetido en el mismo archivo
- **WHEN** el archivo contiene una fila con `codigo = "ALGX800"` que ya existe en `products`, o contiene dos filas con el mismo código `"NUEVO-01"`
- **THEN** el backend clasifica la fila coincidente en BD y la segunda aparición en el archivo como `SKIPPED_DUPLICATE` con el motivo exacto, conservando intacto el producto existente en BD

#### Scenario: Omisión de duplicados por nombre normalizado cuando la fila no tiene código
- **WHEN** una fila viene con `codigo` vacío y su `nombre` coincide exactamente (tras `trim`, colapso de espacios múltiples y comparación sin distinción de mayúsculas/minúsculas) con un producto ya existente en `products` o con una fila previa sin código del mismo archivo
- **THEN** el backend clasifica la fila como `SKIPPED_DUPLICATE` para evitar duplicar productos sin código al reimportar

#### Scenario: Asociación de categoría, unidad base, stock mínimo por defecto y carga en dos tiempos (Precio pendiente)
- **WHEN** una fila válida omite `categoria`, `unidad_base`, `costo_usd`, `margen_pct`, `precio_venta_usd`, `stock_inicial` y `stock_minimo`
- **THEN** el sistema resuelve `categoria = "General"`, `unidad_base = "Unidad"` (`UND`), `referenceUnitCostBaseUsd = 0.000000`, `markupPct = 40.0000`, `salePrice = 0.0000`, `minimumStock = 5.0000`, `initialStock = 0.0000` y clasifica la fila como `READY_PRICE_PENDING`

#### Scenario: Detección de categoría nueva, omisión de oferta inválida con aviso y rechazo de unidad/stock inválido
- **WHEN** una fila trae una categoría nueva `"Cerrajería"` que no existe en `categories`
- **THEN** la previsualización la marca como categoría nueva a crear al confirmar sin fallar
- **WHEN** una fila trae `oferta $ >= venta bcv` (o `oferta $ > 0` cuando el precio regular está pendiente)
- **THEN** el backend **no rechaza la fila**, omite `offerPriceUsd` (`null`), clasifica la fila como válida (`READY` o `READY_PRICE_PENDING`) e incluye un mensaje de aviso explicando por qué se omitió la oferta
- **WHEN** una fila trae una `unidad_base` que no coincide con ninguna unidad ni abreviatura en `units`, o trae `stock_inicial = 1.5` o `stock_minimo = 1.5` para una unidad con `allows_fraction = false` (ej. `UND` o `GAL`), o trae `stock_inicial < 0`, o trae `oferta $ <= 0`
- **THEN** el backend clasifica únicamente esa fila como `ERROR` con su detalle específico sin invalidar el resto de filas válidas del archivo
