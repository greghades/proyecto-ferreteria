# Propuesta: 02-catalogo-buscador (Catálogo, Precios Bimoneda, Presentaciones y Buscador de Mostrador)

## Por qué
Tras establecer la base del backend, la autenticación JWT (`ADMIN` / `OPERATOR`), la auditoría y la gestión de tasa de cambio USD/VES en el Slice 1, el módulo de catálogo (`frontend/src/routes/catalogo.tsx`) aún opera sobre arreglos simulados en memoria (`StoreProvider`) que no persisten en PostgreSQL ni aplican las reglas reales del negocio (códigos autogenerados para productos sin código, costo base a 6 decimales, margen predeterminado del 40%, precio manual sin sobrescribir el margen configurado, `offer_price_usd`, presentaciones `product_units`, estado `"Precio pendiente"` y ocultamiento estricto de costos/márgenes al `OPERATOR` desde el backend).

## Qué cambia
1. **Migración Flyway (`V2__init_catalog.sql`):**
   - Creación de únicamente las 4 tablas del módulo catálogo: `categories`, `units`, `products` y `product_units`, junto con la secuencia `product_internal_code_seq` para autogenerar códigos internos (`INT-0001`, `INT-0002`, ...).
   - Seed inicial de categorías (`General`, `Tornillería`, `Material eléctrico`, `Plomería`, `Herramientas`, `Pinturas`) y unidades base (`Unidad`/`UND`, `Metro`/`m`, `Kilogramo`/`kg`, `Caja`/`CAJ`, `Paquete`/`PAQ`, `Rollo`/`ROL`, `Galón`/`GAL`).
2. **Backend (`catalog/`):**
   - CRUD de categorías (`/api/categories`) y unidades (`/api/units`): lectura para cualquier usuario autenticado; creación/edición exclusiva para `ADMIN`.
   - CRUD de productos (`/api/products`) y presentaciones (`/api/products/{id}/units`):
     - Código único (`products.code`): acepta código manual de fabricante o autogeneración interna (`INT-XXXX`) si se omite o viene vacío.
     - Precisión exacta con `BigDecimal`: costo base `NUMERIC(16,6)`, margen `NUMERIC(8,4)` (default `40.0000`), precio de venta `NUMERIC(14,4)`, `offer_price_usd` `NUMERIC(14,4)` opcional y `minimum_stock` `NUMERIC(14,4)`.
     - Soporte para precio calculado por margen y precio manual (calculando `effectiveMarkupPct` sin sobrescribir `markup_pct`).
     - Estado derivado `pricePending` (`sale_price == 0`) y cálculo dinámico de `salePriceVes` y `offerPriceVes` usando la tasa USD/VES vigente.
     - Proyección diferenciada por rol: los endpoints de lectura **nunca exponen costos ni márgenes (`referenceUnitCostBaseUsd`, `markupPct`, `effectiveMarkupPct`) al rol `OPERATOR`**.
     - Auditoría obligatoria en `audit_logs` al crear productos o modificar costos/precios.
   - Buscador rápido de mostrador (`GET /api/products?q=...&categoryId=...&pricePending=...&includeInactive=...`) optimizado por código y nombre.
3. **Frontend (`frontend/src/routes/catalogo.tsx` + `frontend/src/services/api.ts`):**
   - Conectar la pantalla de Catálogo y Consulta de Precios a la API real de Spring Boot (eliminando *mock data* de catálogo en esta pantalla).
   - Buscador rápido con foco automático por código o nombre, filtro por categoría y filtro de `"Precio pendiente"`.
   - Vista diferenciada por rol: el `OPERATOR` no ve en el DOM columnas de costo/margen ni botones CRUD; el `ADMIN` puede crear/editar productos (sin campo de stock inicial, que corresponde al Slice 3), configurar presentaciones `product_units` y gestionar categorías/unidades.
   - Resaltar productos con badge ámbar `"Precio pendiente"` y badge `"Oferta $"`.

## Capacidades (Specs)
### Capacidades nuevas
- `catalog-master-data`: Gestión y seeds de categorías (`categories`) y unidades (`units` con bandera `allows_fraction`), con escritura restringida a `ADMIN`.
- `catalog-products-pricing`: Gestión de productos (`products`), códigos manuales o autogenerados (`INT-XXXX`), cálculo de precios con `BigDecimal`, precio manual vs margen, `offer_price_usd`, presentaciones (`product_units`), buscador rápido, auditoría en `audit_logs` y ocultamiento de costos/márgenes al `OPERATOR`.
- `ui-catalog-search`: Pantalla `/catalogo` conectada a la API real para buscador rápido de mostrador, gestión de productos/presentaciones/maestros por `ADMIN` y vista segura para `OPERATOR`.

## Fuera de Alcance (estricto en este slice)
- **Inventario (`product_stock` e `inventory_movements`):** Se implementa en el **Slice 3 (`03-inventario-movimientos`)**. En este slice no se crean tablas de stock ni se captura stock inicial desde `/catalogo`.
- **Importación masiva Excel (`.xlsx`/`.csv`):** Slice 4 (`04-importacion-excel`).
- **POS y ventas (`sales`, `sale_items`, `sale_payments`):** Slice 5 (`05-pos-contado-caja`).
- **Clientes/CxC y Compras/CxP:** Slices 6 y 7.
- Calibración por peso y presupuestos (Fuera de Alcance del MVP).

## Impacto
- **Base de datos:** Nueva migración `V2__init_catalog.sql` en PostgreSQL local.
- **Backend:** Nuevo módulo `com.ferreteriavm.api.catalog` + pruebas de integración.
- **Frontend:** Actualización de `frontend/src/services/api.ts`, `frontend/src/routes/catalogo.tsx` y nuevas pruebas en `frontend/src/test/`.
