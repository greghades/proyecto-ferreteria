# Proposal: 09-unidades-decimales-estrictos

## Why

Actualmente el catálogo semilla tiene `Galón (GAL)` configurado con `allows_fraction = TRUE`, lo que permite registrar, vender y mover cantidades ilógicas como `1,37` galones de pintura. Además, existen brechas de congruencia: `product_units` permite activar decimales aunque su unidad sea entera, `minimumStock` no valida `allows_fraction` en catálogo ni en importación Excel, y el formulario de compras en el frontend no restringe decimales antes de enviar al backend.

## What Changes

- **Migración Flyway (`V8__normalize_units_and_strict_fractions.sql`):**
  - Corregir `Galón (GAL)` de `allows_fraction = TRUE` a `FALSE`.
  - Agregar al catálogo de unidades estándar (de forma idempotente sin fallar si ya existen):
    - **Solo enteros (`allows_fraction = FALSE`):** `Cuarto` (`1/4 GAL`), `Cuñete` (`CUN`), `Saco` (`SAC`), `Par` (`PAR`) — junto a `Unidad (UND)`, `Galón (GAL)`, `Caja (CAJ)`, `Paquete (PAQ)` y `Rollo (ROL)`.
    - **Permiten decimales (`allows_fraction = TRUE`):** `Litro` (`L`) — junto a `Metro (m)` y `Kilogramo (kg)`.
  - Sincronizar cualquier fila existente en `product_units` cuya unidad referenciada tenga `allows_fraction = FALSE` para fijarla en `FALSE`.
- **Backend — Congruencia estricta de `allows_fraction` en todas las operaciones:**
  - **Unidades y Presentaciones (`UnitService` y `ProductService`):** prohibir crear o actualizar una presentación (`product_units`) con `allowsFraction = true` cuando su unidad (`units.allowsFraction`) sea `false` (`400 Bad Request`). Al cambiar una unidad de `allowsFraction = true` a `false` (`PUT /api/units/{id}`), actualizar automáticamente a `false` todas sus `product_units` asociadas para mantener congruencia total.
  - **Catálogo (`ProductService`):** validar `minimumStock` contra `baseUnit.allowsFraction` al crear o editar un producto (`400 Bad Request` si tiene parte decimal en unidad entera).
  - **Importación Excel (`ExcelImportService`):** validar tanto `stock_inicial` como `stock_minimo` contra `baseUnit.allowsFraction`, clasificando la fila como `ERROR` si trae decimales en unidad entera.
  - **Ventas (`SaleService`), Compras (`PurchaseService`) e Inventario (`InventoryService`):** mantener y reforzar con tests la validación estricta de `allows_fraction` (tanto sobre la cantidad ingresada como sobre la cantidad convertida en unidad base) incluyendo `Galón (GAL)` como entero.
- **Frontend — Validación y claridad visual en todas las pantallas operativas:**
  - **Catálogo (`frontend/src/routes/catalogo.tsx`):**
    - Mostrar claramente en `Categorías / Unidades` el badge `"Permite decimales"` o `"Solo enteros"` por unidad.
    - En el modal de producto, ajustar `step`/`min` y validar `minimumStock` según `baseUnit.allowsFraction`.
    - En el modal de presentaciones (`product_units`), deshabilitar la casilla "Permite decimales" y forzarla a `false` cuando la unidad seleccionada sea solo entera (con texto explicativo).
  - **Compras (`frontend/src/routes/compras.tsx`):** respetar `allowsFraction` del producto/presentación seleccionada ajustando `step`/`min` y bloqueando decimales con mensaje claro antes de enviar.
  - **POS (`frontend/src/routes/pos.tsx`):** reforzar el indicador `"Solo enteros"` y el bloqueo inmediato de cantidades decimales en unidades no fraccionables (como `Galón`).

## Capabilities

### New Capabilities

*(Ninguna — este cambio endurece y amplía capacidades existentes del catálogo, importación y pantallas operativas.)*

### Modified Capabilities

- `catalog-master-data`: Normalizar unidades semilla (`Galón` pasa a `allows_fraction = false`), incorporar `Litro (L)`, `Cuarto (1/4 GAL)`, `Cuñete (CUN)`, `Saco (SAC)` y `Par (PAR)`, y sincronizar `product_units` a `false` cuando una unidad pase a ser solo entera.
- `catalog-products-pricing`: Validar `minimumStock` según `baseUnit.allowsFraction` en creación/edición de productos y prohibir presentaciones (`product_units`) con `allowsFraction = true` sobre unidades con `allowsFraction = false`.
- `excel-bulk-import`: Validar también `stock_minimo` (además de `stock_inicial`) contra `baseUnit.allowsFraction` al previsualizar e importar filas.
- `ui-catalog-search`: Mostrar explícitamente `"Solo enteros"` vs `"Permite decimales"` en gestión de unidades, restringir `minimumStock` en el formulario de producto y bloquear la opción de decimales en presentaciones de unidades enteras.
- `ui-purchases-ap`: Validar `allowsFraction` en las líneas de compra en `/compras` ajustando el campo numérico a enteros y bloqueando cantidades decimales cuando la unidad no admita fracciones.

## Impact

- **Base de datos:** Nueva migración Flyway `V8__normalize_units_and_strict_fractions.sql` (compatible con PostgreSQL 16 y H2 `MODE=PostgreSQL`).
- **Backend:** `UnitService`, `ProductService`, `ProductUnitRepository`, `ExcelImportService`, `CatalogIntegrationTest`, `InventoryIntegrationTest`, `PosCashSalesIntegrationTest`, `PurchasesAndPayablesIntegrationTest`, `ExcelImportIntegrationTest`.
- **Frontend:** `frontend/src/routes/catalogo.tsx`, `frontend/src/routes/compras.tsx`, `frontend/src/routes/pos.tsx` y tests (`catalog.test.tsx`, `compras.test.tsx`).
