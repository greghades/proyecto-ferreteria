# Tareas de Implementación: 02-catalogo-buscador

> Orden obligatorio según `AGENTS.md`: **Migración Flyway → Backend + Tests → Conexión Frontend (`frontend/`)**.

## 1. Migración Flyway del Catálogo
- [x] 1.1 Crear `backend/src/main/resources/db/migration/V2__init_catalog.sql` únicamente con las tablas `categories`, `units`, `products`, `product_units`, la secuencia `product_internal_code_seq` y los `CHECK`/índices requeridos (`NUMERIC(16,6)` para costo base, `NUMERIC(8,4)` para margen, `NUMERIC(14,4)` para precios, stock mínimo y factores de conversión).
- [x] 1.2 Incluir en `V2__init_catalog.sql` los seeds iniciales de categorías (`General`, `Tornillería`, `Material eléctrico`, `Plomería`, `Herramientas`, `Pinturas`) y unidades (`Unidad/UND`, `Metro/m`, `Kilogramo/kg`, `Caja/CAJ`, `Paquete/PAQ`, `Rollo/ROL`, `Galón/GAL`).

## 2. Backend: Maestros, Productos, Precios, Presentaciones y Tests
- [x] 2.1 Añadir `DuplicateResourceException` (`409 Conflict`) en `common/` y su handler en `GlobalExceptionHandler`.
- [x] 2.2 Implementar entidades JPA y repositorios en `com.ferreteriavm.api.catalog`: `Category`, `Unit`, `Product` (con `BigDecimal`, sin `float`/`double`), `ProductUnit`, más consultas de búsqueda por `code`/`name`, `categoryId` y `pricePending`.
- [x] 2.3 Implementar `CategoryService`/`CategoryController` (`/api/categories`) y `UnitService`/`UnitController` (`/api/units`) con lectura para autenticados y escritura exclusiva `ADMIN` (`@PreAuthorize("hasRole('ADMIN')")`).
- [x] 2.4 Implementar `ProductPricingCalculator` y `ProductService`:
  - Generación automática de código interno (`INT-XXXX`) usando `product_internal_code_seq` cuando `code` viene vacío, o validación de código manual único (`409` si duplicado).
  - Cálculo `BigDecimal` con costo 6 dec, margen por defecto `40.0000` %, precio manual sin sobrescribir `markup_pct`, cálculo de `effectiveMarkupPct`, bandera `pricePending` (`sale_price == 0`), `offer_price_usd` opcional y conversión dinámica a VES con la tasa vigente.
  - Gestión de presentaciones `product_units` (validando `conversionFactorToBase > 0`, duplicados y `allowsFraction`).
  - Auditoría obligatoria en `audit_logs` vía `AuditService` al crear o actualizar costos/precios.
  - Proyección segura por rol: nunca devolver `referenceUnitCostBaseUsd`, `markupPct` ni `effectiveMarkupPct` a `OPERATOR`.
- [x] 2.5 Implementar `ProductController` (`/api/products` y `/api/products/{id}/units`) con reglas RBAC en `SecurityConfig` + `@PreAuthorize("hasRole('ADMIN')")` para mutaciones.
- [x] 2.6 Escribir tests de integración en `backend/src/test/java/com/ferreteriavm/api/CatalogIntegrationTest.java`:
  - Verificación de seeds de categorías y unidades tras Flyway `V2`.
  - Alta de producto con código manual, autogeneración (`INT-XXXX`) cuando código está vacío y rechazo `409 Conflict` ante código duplicado.
  - Cálculo de precio con costo 6 decimales y margen 40%, precio manual sin sobrescribir `markup_pct`, estado `pricePending = true`, `offer_price_usd` y auditoría en `audit_logs`.
  - Gestión de `product_units` (alta válida, rechazo `400` factor <= 0, rechazo `409` unidad duplicada).
  - Buscador rápido `?q=...&categoryId=...&pricePending=...` y conversión dinámica a VES.
  - Seguridad RBAC: `OPERATOR` no recibe costos ni márgenes en JSON (`null`) y recibe `403 Forbidden` en cualquier `POST`/`PUT`/`PATCH`/`DELETE` de categorías, unidades, productos o presentaciones.
- [x] 2.7 Ejecutar `mvn test` en `backend/` y validar la migración `V2` + `ddl-auto=validate` contra PostgreSQL 16 local (`docker compose`).

## 3. Frontend: Catálogo Real y Buscador Rápido de Mostrador
- [x] 3.1 Agregar tipos y funciones HTTP de categorías, unidades, productos y `product_units` en `frontend/src/services/api.ts`.
- [x] 3.2 Conectar `frontend/src/routes/catalogo.tsx` a la API real usando TanStack Query (eliminando mock data de catálogo en esta ruta), con buscador instantáneo por código/nombre, filtro por categoría y filtro `"Precio pendiente"`.
- [x] 3.3 Implementar vista diferenciada por rol en `catalogo.tsx`: ocultar en el DOM columnas de costo/margen y botones CRUD cuando el usuario es `OPERATOR`; mostrar badge ámbar `"Precio pendiente"` y badge `"Oferta $"`.
- [x] 3.4 Actualizar `ProductDialog` para `ADMIN`: código opcional (hint de autogeneración), categoría, unidad base, costo USD (6 decimales), margen % (default 40%), precio venta calculado/manual (mostrando margen efectivo), precio oferta USD, stock mínimo, sección de presentaciones `product_units`, y eliminar el campo `"Stock inicial"` (Slice 3).
- [x] 3.5 Agregar gestión rápida de categorías y unidades para `ADMIN` desde `/catalogo`.
- [x] 3.6 Agregar pruebas unitarias/UI en `frontend/src/test/catalog.test.tsx` (ocultamiento de costos/acciones para `OPERATOR`, buscador y filtros, badges `"Precio pendiente"` y `"Oferta $"`) y ejecutar `tsc --noEmit`, `npm test` y `npm run build` en `frontend/`.
