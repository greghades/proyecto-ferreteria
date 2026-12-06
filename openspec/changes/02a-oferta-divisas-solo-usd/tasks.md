# Tareas de Implementación: 02a-oferta-divisas-solo-usd

> Orden obligatorio según `AGENTS.md`: **Migración Flyway (N/A: verificado contra modelo actual) → Backend + Tests → Conexión Frontend (`frontend/`)**.

## 1. Verificación de Modelo de Datos y Documentación
- [x] 1.1 Confirmar que `V2__init_catalog.sql` y `docs/context/02-modelo-datos.md` no requieren cambios de esquema (`products.sale_price` y `products.offer_price_usd` ya están separados).

## 2. Backend (`backend/`)
- [x] 2.1 Eliminar `offerPriceVes` de `ProductResponse.java` y de `ProductService.toResponse(...)`.
- [x] 2.2 En `ProductPricingCalculator.java`, validar que si `salePrice > 0` y `offerPriceUsd != null`, entonces `offerPriceUsd < salePrice` (en caso contrario lanzar `BusinessException` -> `400 Bad Request`).
- [x] 2.3 Actualizar `backend/src/test/java/com/ferreteriavm/api/CatalogIntegrationTest.java` para validar ausencia de `offerPriceVes`, `salePriceVes` calculado siempre sobre `salePrice`, y rechazo `400 Bad Request` cuando `offerPriceUsd >= salePrice`.
- [x] 2.4 Ejecutar `mvn test` en `backend/` y verificar que todas las pruebas pasen.

## 3. Frontend (`frontend/`)
- [x] 3.1 Eliminar `offerPriceVes` de `ProductDto` en `frontend/src/services/api.ts`.
- [x] 3.2 Actualizar `frontend/src/routes/catalogo.tsx`:
  - Mostrar `salePrice` sin tachado en **Precio USD**.
  - Mostrar `salePriceVes` (calculado sobre `salePrice`) en **Precio VES**.
  - Agregar columna **Oferta USD** mostrando `offerPriceUsd` (o `—` si es `null`) y actualizar `colSpan` de la tabla.
  - Agregar nota aclaratoria en `ProductDialog` sobre uso exclusivo en pagos 100% en divisas.
- [x] 3.3 Actualizar `frontend/src/test/catalog.test.tsx` para verificar que se muestran simultáneamente el precio regular en USD/VES y la columna `Oferta USD` sin alterar el precio en Bs.
- [x] 3.4 Ejecutar `npx tsc --noEmit`, `npm test` y `npm run build` en `frontend/`.
