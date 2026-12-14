# Tareas de Implementación: 09-unidades-decimales-estrictos

> Orden obligatorio según `AGENTS.md`: **Migración Flyway → Backend + Tests → Conexión Frontend (`frontend/`)**.

## 1. Migración Flyway de Normalización de Unidades

- [x] 1.1 Crear `backend/src/main/resources/db/migration/V8__normalize_units_and_strict_fractions.sql` (compatible con PostgreSQL 16 y H2 `MODE=PostgreSQL`) que actualice `Galón (GAL)` a `allows_fraction = FALSE`, inserte de forma idempotente `Litro (L, TRUE)`, `Cuarto (1/4 GAL, FALSE)`, `Cuñete (CUN, FALSE)`, `Saco (SAC, FALSE)` y `Par (PAR, FALSE)`, y sincronice `product_units.allows_fraction = FALSE` para toda unidad cuya bandera sea `FALSE`; verificar que Flyway aplica las 8 migraciones limpiamente en `mvn test`.

## 2. Backend: Congruencia Estricta de Decimales en Catálogo, Importación y Operaciones + Tests

- [x] 2.1 Agregar `disableFractionByUnitId(Long unitId)` en `ProductUnitRepository.java` y actualizar `UnitService.java` para que al guardar/editar una unidad con `allowsFraction = false` sincronice automáticamente a `false` todas las filas asociadas en `product_units` dentro de la misma transacción.
- [x] 2.2 Actualizar `ProductService.java` para: (a) rechazar con `400 Bad Request` cualquier `minimumStock` con parte decimal cuando `baseUnit.allowsFraction == false` en `create` y `update`; (b) rechazar con `400 Bad Request` cualquier `POST/PUT /api/products/{id}/units` que intente fijar `allowsFraction = true` sobre una unidad con `allowsFraction = false`.
- [x] 2.3 Actualizar `ExcelImportService.java` para validar también `stock_minimo` (además de `stock_inicial`) contra `baseUnit.allowsFraction`, clasificando la fila como `ERROR` con mensaje claro cuando tenga decimales en una unidad solo entera.
- [x] 2.4 Actualizar y ampliar tests de integración (`CatalogIntegrationTest.java`, `ExcelImportIntegrationTest.java` y verificación de rechazo de `1.37` galones en `PosCashSalesIntegrationTest.java` / `InventoryIntegrationTest.java` / `PurchasesAndPayablesIntegrationTest.java`); ejecutar `cd backend && mvn test` y confirmar 0 fallos.

## 3. Frontend: Control de Decimales por Unidad en Catálogo, Compras y POS + Tests

- [x] 3.1 Actualizar `frontend/src/routes/catalogo.tsx` para: (a) mostrar badges claros `"Permite decimales"` vs `"Solo enteros"` en el modal `Categorías / Unidades`; (b) validar y ajustar `step`/`min` de `minimumStock` según `baseUnit.allowsFraction` en el modal de producto; (c) deshabilitar y forzar a `false` la casilla `"Permite decimales"` en presentaciones (`product_units`) cuando la unidad seleccionada sea solo entera.
- [x] 3.2 Actualizar `frontend/src/routes/compras.tsx` para resolver `allowsFraction` del producto/presentación seleccionada en cada línea, fijar `step="1"` / `min="1"` cuando no admita fracciones y bloquear con mensaje claro cualquier intento de registrar/confirmar cantidades decimales en unidades enteras; reforzar el indicador `"Solo enteros"` en `frontend/src/routes/pos.tsx`.
- [x] 3.3 Actualizar/agregar tests en `frontend/src/test/catalog.test.tsx` y `frontend/src/test/compras.test.tsx` cubriendo la visualización `"Solo enteros"` vs `"Permite decimales"`, el bloqueo de decimales en presentaciones/stock mínimo y el bloqueo de cantidades decimales en `/compras` (ej. `1.37` galones); ejecutar `cd frontend && npx tsc --noEmit && npm test -- --run && npm run build` sin errores.

## Workflow follow-up

- Al concluir y verificar todas las pruebas de backend y el build de frontend en la fase `apply`, archivar el cambio `09-unidades-decimales-estrictos` con OpenSpec, sincronizar `openspec/specs/` y registrar el slice como `Completado` en `docs/mvp-backlog.md`.
