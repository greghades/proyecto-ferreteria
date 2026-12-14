# Design: 09-unidades-decimales-estrictos

## Context

El dominio ya cuenta con la bandera booleana `allows_fraction` en `units` y `product_units`, y ya valida cantidades decimales en `SaleService`, `InventoryService`, `PurchaseService` y en `stock_inicial` de `ExcelImportService`. Sin embargo, la semilla `V2__init_catalog.sql` creó `Galón (GAL)` con `allows_fraction = TRUE`, lo que permitió operar fracciones de galón en todo el sistema, y existen brechas de congruencia en `product_units`, `ProductService.minimumStock`, `ExcelImportService.stock_minimo` y en el cliente de `/compras` y `/catalogo`. Ver `proposal.md` para la motivación y `specs/` para los contratos de comportamiento.

## Goals / Non-Goals

**Goals:**
- Corregir `Galón (GAL)` a `allows_fraction = FALSE` y sembrar las nuevas unidades (`Litro`/`L` fraccionable; `Cuarto`/`1/4 GAL`, `Cuñete`/`CUN`, `Saco`/`SAC`, `Par`/`PAR` enteras) mediante migración Flyway `V8` idempotente y compatible con PostgreSQL 16 y H2 (`MODE=PostgreSQL`).
- Garantizar congruencia total entre `units.allows_fraction` y `product_units.allows_fraction`: prohibir habilitar decimales en una presentación cuya unidad es entera y sincronizar `product_units` a `false` si el `ADMIN` pasa una unidad de fraccionable a entera.
- Cerrar las validaciones de `allows_fraction` faltantes en backend (`ProductService.minimumStock`, `ExcelImportService.stock_minimo`) y frontend (`compras.tsx`, `catalogo.tsx`, refuerzo en `pos.tsx`).

**Non-Goals:**
- No se modifican retroactivamente ventas, compras o movimientos históricos ya confirmados en la base de datos.
- No se elimina la columna `product_units.allows_fraction` (se mantiene para compatibilidad del esquema y porque un `ADMIN` podría opcionalmente restringir a enteros una presentación específica de una unidad fraccionable, p.ej. vender cable en presentación de rollo de 100 m solo por enteros, pero nunca al revés).

## Decisions

1. **Migración Flyway `V8__normalize_units_and_strict_fractions.sql` idempotente (PostgreSQL + H2):**
   - *Decisión:* Usar `UPDATE units SET allows_fraction = FALSE WHERE LOWER(name) IN ('galón', 'galon') OR UPPER(abbreviation) = 'GAL';`, seguido de `INSERT INTO units (...) SELECT ... WHERE NOT EXISTS (SELECT 1 FROM units WHERE LOWER(name) = ...)` para cada nueva unidad (`Litro`/`L` `TRUE`; `Cuarto`/`1/4 GAL`, `Cuñete`/`CUN`, `Saco`/`SAC`, `Par`/`PAR` `FALSE`), y finalmente `UPDATE product_units SET allows_fraction = FALSE WHERE unit_id IN (SELECT id FROM units WHERE allows_fraction = FALSE);`.
   - *Por qué `WHERE NOT EXISTS` en lugar de `ON CONFLICT DO NOTHING`:* Garantiza 100% compatibilidad tanto en PostgreSQL 16 como en H2 `MODE=PostgreSQL` usado en tests de integración (incluyendo pruebas existentes que crean `Litro` manualmente en `CatalogIntegrationTest`).
   - *Atención a tests existentes:* `CatalogIntegrationTest` actualmente crea `Litro` (`POST /api/units` con `name: "Litro"`). Como `Litro` pasará a ser unidad semilla en `V8`, actualizaremos `CatalogIntegrationTest` para crear una unidad de prueba distinta (ej. `"Tonelada"` / `"TON"` o `"Mililitro"` / `"mL"`) y verificar que `Litro` y `Galón` ya existen en la semilla con sus banderas correctas.

2. **Regla de congruencia estricta `product_units.allows_fraction <= units.allows_fraction`:**
   - *Decisión:* En `ProductService.addProductUnit` y `updateProductUnit`, si `!unit.isAllowsFraction() && Boolean.TRUE.equals(request.allowsFraction())`, lanzar `BusinessException("La unidad '<nombre>' no permite cantidades decimales")`.
   - En `UnitService.update`, si `unit.isAllowsFraction()` pasa de `true` a `false` (o queda en `false`), ejecutar `productUnitRepository.disableFractionByUnitId(unit.getId())` dentro de la misma transacción `@Transactional`.

3. **Validación uniforme de parte decimal con `BigDecimal`:**
   - *Decisión:* Validar `value.stripTrailingZeros().scale() > 0` para `minimumStock` en `ProductService` y `stock_minimo` en `ExcelImportService` cuando `!baseUnit.isAllowsFraction()`. En `frontend/src/routes/compras.tsx`, `catalogo.tsx` y `pos.tsx`, usar `!Number.isInteger(n)` (y `step="1"`, `min="1"` o `min="0"` según corresponda) para rechazar decimales inmediatamente en UI antes de enviar al backend.

## Risks / Trade-offs

- **[Colisión de nombres en `CatalogIntegrationTest` al sembrar `Litro`]** → Se actualiza el test para validar la semilla de `Litro`/`Galón`/`Cuarto`/`Cuñete`/`Saco`/`Par` y usar otra unidad nueva en la prueba de creación `POST /api/units`.
- **[Productos ya existentes en BD local con `Galón` que tuvieran `minimum_stock` o `product_stock` decimal]** → La migración `V8` no altera `product_stock` histórico para no romper trazabilidad del Kardex; solo normaliza `units` y `product_units`. Si algún producto existente tenía `minimum_stock` decimal en una unidad entera, al editarlo la UI/API pedirá un número entero.

## Migration Plan

- Al iniciar el backend, Flyway aplica automáticamente `V8__normalize_units_and_strict_fractions.sql` sobre PostgreSQL local sin downtime ni pérdida de datos.
- Rollback: en caso de necesitar volver a permitir decimales en una unidad específica, el `ADMIN` puede ajustarlo directamente desde `Catálogo → Categorías / Unidades` sin necesidad de rollback de BD.
