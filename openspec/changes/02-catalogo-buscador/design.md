# Diseño Técnico: 02-catalogo-buscador

## Contexto
- Este slice construye el catálogo maestro sobre la base del Slice 1 (`auth-rbac`, `exchange-rates`, `audit_logs`).
- **Invariantes a cumplir:**
  - `BigDecimal` en Java y `NUMERIC` en PostgreSQL: `NUMERIC(16,6)` para `reference_unit_cost_base_usd`, `NUMERIC(8,4)` para `markup_pct`, `NUMERIC(14,4)` para `sale_price`, `offer_price_usd`, `minimum_stock` y `conversion_factor_to_base`. Prohibido `float`/`double`.
  - **Sin adelantar tablas:** `V2__init_catalog.sql` crea únicamente `categories`, `units`, `products`, `product_units` y la secuencia `product_internal_code_seq`. No toca `product_stock`, `inventory_movements`, `sales` ni `purchases`.
  - **Seguridad RBAC en backend:** El rol `OPERATOR` recibe únicamente proyección pública de mostrador (`referenceUnitCostBaseUsd = null`, `markupPct = null`, `effectiveMarkupPct = null`), y cualquier operación de escritura (`POST`/`PUT`/`PATCH`/`DELETE`) responde `403 Forbidden`.
  - **Auditoría:** Crear productos o modificar `reference_unit_cost_base_usd`, `markup_pct`, `sale_price` u `offer_price_usd` persiste un registro en `audit_logs` vía `AuditService`.

## Decisiones de Arquitectura

### 1. Migración SQL (`V2__init_catalog.sql`)
Ubicación: `backend/src/main/resources/db/migration/V2__init_catalog.sql`

- `categories`:
  - `id BIGSERIAL PRIMARY KEY`
  - `name VARCHAR(100) NOT NULL UNIQUE`
  - `description VARCHAR(255) NULL`
- `units`:
  - `id BIGSERIAL PRIMARY KEY`
  - `name VARCHAR(64) NOT NULL UNIQUE`
  - `abbreviation VARCHAR(16) NOT NULL`
  - `allows_fraction BOOLEAN NOT NULL DEFAULT FALSE`
- `product_internal_code_seq`: secuencia `START WITH 1 INCREMENT BY 1` para generar códigos internos `INT-0001`, `INT-0002`, ... cuando el usuario deje vacío el código.
- `products`:
  - `id BIGSERIAL PRIMARY KEY`
  - `category_id BIGINT NOT NULL REFERENCES categories(id)`
  - `base_unit_id BIGINT NOT NULL REFERENCES units(id)`
  - `code VARCHAR(64) NOT NULL UNIQUE`
  - `name VARCHAR(200) NOT NULL`
  - `reference_unit_cost_base_usd NUMERIC(16,6) NOT NULL DEFAULT 0.000000 CHECK (reference_unit_cost_base_usd >= 0)`
  - `markup_pct NUMERIC(8,4) NOT NULL DEFAULT 40.0000 CHECK (markup_pct >= 0)`
  - `sale_price NUMERIC(14,4) NOT NULL DEFAULT 0.0000 CHECK (sale_price >= 0)`
  - `offer_price_usd NUMERIC(14,4) NULL CHECK (offer_price_usd IS NULL OR offer_price_usd > 0)`
  - `minimum_stock NUMERIC(14,4) NOT NULL DEFAULT 0.0000 CHECK (minimum_stock >= 0)`
  - `is_active BOOLEAN NOT NULL DEFAULT TRUE`
  - `created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
  - `updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
  - Índices: `idx_products_name` sobre `LOWER(name)` o `name`, `idx_products_category` sobre `category_id`.
- `product_units`:
  - `id BIGSERIAL PRIMARY KEY`
  - `product_id BIGINT NOT NULL REFERENCES products(id)`
  - `unit_id BIGINT NOT NULL REFERENCES units(id)`
  - `conversion_factor_to_base NUMERIC(14,4) NOT NULL CHECK (conversion_factor_to_base > 0)`
  - `can_purchase BOOLEAN NOT NULL DEFAULT TRUE`
  - `can_sell BOOLEAN NOT NULL DEFAULT TRUE`
  - `allows_fraction BOOLEAN NOT NULL DEFAULT FALSE`
  - `CONSTRAINT uq_product_units_product_unit UNIQUE (product_id, unit_id)`

**Seeds iniciales en `V2__init_catalog.sql`:**
- Categorías: `'General'`, `'Tornillería'`, `'Material eléctrico'`, `'Plomería'`, `'Herramientas'`, `'Pinturas'`.
- Unidades:
  - `'Unidad'` (`'UND'`, `allows_fraction = FALSE`)
  - `'Metro'` (`'m'`, `allows_fraction = TRUE`)
  - `'Kilogramo'` (`'kg'`, `allows_fraction = TRUE`)
  - `'Caja'` (`'CAJ'`, `allows_fraction = FALSE`)
  - `'Paquete'` (`'PAQ'`, `allows_fraction = FALSE`)
  - `'Rollo'` (`'ROL'`, `allows_fraction = FALSE`)
  - `'Galón'` (`'GAL'`, `allows_fraction = TRUE`)

### 2. Estructura Backend (`com.ferreteriavm.api.catalog`)
- `Category`, `CategoryRepository`, `CategoryService`, `CategoryController`
- `Unit`, `UnitRepository`, `UnitService`, `UnitController`
- `Product`, `ProductRepository`, `ProductPricingCalculator`, `ProductService`, `ProductController`
- `ProductUnit`, `ProductUnitRepository`
- `dto/`: `CategoryRequest`, `CategoryResponse`, `UnitRequest`, `UnitResponse`, `ProductRequest`, `ProductResponse`, `ProductUnitRequest`, `ProductUnitResponse`.
- Agregar excepción `DuplicateResourceException` (`409 Conflict`) en `common/` + handler en `GlobalExceptionHandler` para códigos o nombres duplicados.

### 3. Reglas de Código y Cálculo de Precios (`ProductPricingCalculator` + `ProductService`)
1. **Código (`code`):**
   - Si `code` es nulo o blanco al crear: consultar `nextval('product_internal_code_seq')` (compatible con PostgreSQL y H2 `MODE=PostgreSQL`), formateando `String.format("INT-%04d", seq)` y verificando que no exista colisión en `products.code` (si ya existiera un código manual igual, avanzar hasta obtener uno libre).
   - Si `code` se provee manualmente: normalizar `trim().toUpperCase()`. Si ya existe en otro producto, lanzar `DuplicateResourceException` (`409 Conflict`).
2. **Costo, Margen y Precio (`BigDecimal`, `RoundingMode.HALF_UP`):**
   - `cost = request.referenceUnitCostBaseUsd() != null ? request.referenceUnitCostBaseUsd().setScale(6, HALF_UP) : BigDecimal.ZERO.setScale(6)`
   - `markupPct = request.markupPct() != null ? request.markupPct().setScale(4, HALF_UP) : new BigDecimal("40.0000")`
   - **Caso precio manual:** Si `request.salePrice() != null`:
     - Se guarda `salePrice = request.salePrice().setScale(4, HALF_UP)` exactamente como se indicó, **sin sobrescribir `markupPct`**.
   - **Caso precio calculado:** Si `request.salePrice() == null`:
     - Si `cost.compareTo(BigDecimal.ZERO) > 0`:
       `factor = BigDecimal.ONE.add(markupPct.divide(new BigDecimal("100"), 8, HALF_UP))`
       `salePrice = cost.multiply(factor).setScale(4, HALF_UP)`
     - Si `cost.compareTo(BigDecimal.ZERO) == 0`:
       `salePrice = BigDecimal.ZERO.setScale(4)` (queda como **"Precio pendiente"**).
   - **Margen efectivo (solo lectura para `ADMIN`):**
     - Si `cost.compareTo(BigDecimal.ZERO) > 0 && salePrice.compareTo(BigDecimal.ZERO) > 0`:
       `effectiveMarkupPct = salePrice.subtract(cost).divide(cost, 8, HALF_UP).multiply(new BigDecimal("100")).setScale(4, HALF_UP)`
     - De lo contrario `null`.
   - **Bandera `pricePending`:** `salePrice.compareTo(BigDecimal.ZERO) == 0`.
   - **Conversión dinámica a VES:** Se consulta la tasa vigente `rateVesPerUsd` desde `ExchangeRateRepository.findTopByOrderByRecordedAtDescIdDesc()`:
     - `salePriceVes = salePrice.multiply(rateVesPerUsd).setScale(4, HALF_UP)`
     - `offerPriceVes = offerPriceUsd != null ? offerPriceUsd.multiply(rateVesPerUsd).setScale(4, HALF_UP) : null`
3. **Presentaciones (`product_units`):**
   - Validar que `unit_id` exista, que no sea igual a `base_unit_id` con factor distinto o duplicado dentro del producto (`409 Conflict` si ya existe ese `unit_id` en el producto) y que `conversion_factor_to_base > 0`.
   - Si no se especifica `allowsFraction`, heredar `unit.isAllowsFraction()`.
4. **Proyección por rol:**
   - `ProductResponse.from(Product p, List<ProductUnit> units, BigDecimal rateVesPerUsd, boolean includeCostDetails)`:
     - Cuando `includeCostDetails == false` (`OPERATOR`), fijar `referenceUnitCostBaseUsd = null`, `markupPct = null` y `effectiveMarkupPct = null` antes de serializar.

### 4. Endpoints REST
- **Maestros:**
  - `GET /api/categories` (autenticados)
  - `POST /api/categories`, `PUT /api/categories/{id}` (`ADMIN`)
  - `GET /api/units` (autenticados)
  - `POST /api/units`, `PUT /api/units/{id}` (`ADMIN`)
- **Productos y Buscador:**
  - `GET /api/products?q=&categoryId=&pricePending=&includeInactive=false` (autenticados; ordenados por `name ASC`, filtro case-insensitive en `code` o `name`)
  - `GET /api/products/{id}` (autenticados)
  - `POST /api/products` (`ADMIN`, `201 Created`)
  - `PUT /api/products/{id}` (`ADMIN`, `200 OK`)
  - `PATCH /api/products/{id}/status` (`ADMIN`, activar/desactivar producto sin borrado físico)
- **Presentaciones (`product_units`):**
  - `POST /api/products/{id}/units` (`ADMIN`, `201 Created`)
  - `PUT /api/products/{id}/units/{productUnitId}` (`ADMIN`, `200 OK`)
  - `DELETE /api/products/{id}/units/{productUnitId}` (`ADMIN`, `204 No Content`)

### 5. Integración en Frontend (`frontend/`)
- `frontend/src/services/api.ts`: agregar tipos (`CategoryDto`, `UnitDto`, `ProductDto`, `ProductUnitDto`, `ProductPayload`, `ProductUnitPayload`) y llamadas REST reales con TanStack Query (`useQuery` / `useMutation` / `invalidateQueries`).
- `frontend/src/routes/catalogo.tsx`:
  - Reemplazar lectura/edición de `products` en `useStore()` por `fetchProducts`, `fetchCategories`, `fetchUnits` y mutaciones contra `/api/products`, `/api/categories` y `/api/units`.
  - Mantener los otros módulos que aún no llegan a su slice (`inventario.tsx`, `pos.tsx`, `compras.tsx`, `importar.tsx`, `index.tsx`) sin romperse, preservando `useStore()` intacto para ellos hasta sus respectivos slices.
  - Buscador rápido con `autoFocus`, búsqueda instantánea (debounce suave o reactiva) por código o nombre, chips/botones de categoría y filtro rápido `"Precio pendiente"`.
  - **Tabla de productos:**
    - Columnas para todos: `Código`, `Nombre` (con badge ámbar `"Precio pendiente"` si `pricePending`, badge `"Oferta $"` si `offerPriceUsd != null`, y conteo/detalle de presentaciones si tiene), `Categoría`, `Unidad`, `Precio USD`, `Precio VES`.
    - Columnas exclusivas `ADMIN` (no renderizadas en el DOM para `OPERATOR`): `Costo USD` (6 dec o 4 dec formateado), `Margen %` (indicando margen efectivo si difiere por precio manual), botón `Editar` y acción de estado/presentaciones.
  - **Modal `ProductDialog` (`ADMIN`):**
    - Campos: Código (opcional: hint *"Dejar vacío para autogenerar INT-XXXX"*), Nombre, Categoría (selector + acceso rápido a crear categoría), Unidad base (selector + acceso rápido a crear unidad), Costo USD (hasta 6 decimales), Margen % (default `40`), Precio Venta USD (calculado automáticamente al editar costo/margen, con opción de sobrescribir manualmente mostrando margen efectivo sin alterar el margen configurado), Precio Oferta Divisas USD (opcional), Stock mínimo (referencia para alertas del Slice 3), y sección de **Presentaciones (`product_units`)** para añadir/eliminar unidades alternativas al editar o tras crear.
    - **Eliminar** el campo `"Stock inicial"` que venía en el prototipo de Lovable, ya que los movimientos e inventario inicial corresponden al Slice 3 (`03-inventario-movimientos`).

## Riesgos y Mitigaciones
- **Secuencia `nextval` entre PostgreSQL y H2 (`MODE=PostgreSQL`):** En PostgreSQL `SELECT nextval('product_internal_code_seq')` devuelve `Long`/`BigInteger`; en H2 `MODE=PostgreSQL` también soporta `NEXT VALUE FOR product_internal_code_seq` o `SELECT nextval('product_internal_code_seq')`. Se verificará explícitamente en `mvn test` (H2) y contra PostgreSQL 16 real.
- **Módulo `pos.tsx` / `inventario.tsx` usando `useStore()`:** No se eliminan `products` de `StoreProvider` en este slice para no romper el build ni las pruebas existentes de pagos (`payments.test.ts`); solo `catalogo.tsx` pasa a consumir la API real.
