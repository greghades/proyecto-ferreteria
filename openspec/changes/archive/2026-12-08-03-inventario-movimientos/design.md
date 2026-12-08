# Diseño Técnico: 03-inventario-movimientos

## Contexto
- Tras los Slices 1 y 2 existen en PostgreSQL las tablas de seguridad/tasas/auditoría (`V1__init_base_auth_rates.sql`) y de catálogo/precios/presentaciones (`V2__init_catalog.sql`). Ver `proposal.md` para la motivación de negocio.
- **Restricciones e invariantes aplicables:**
  - Precisión exacta: `BigDecimal` en Java y `NUMERIC(14,4)` en PostgreSQL para `quantity_base`, `quantity_base_signed`, `quantity_before` y `quantity_after`. Prohibido `float`/`double`.
  - Sin adelantar tablas de slices posteriores: `V3__init_inventory.sql` crea únicamente `product_stock` e `inventory_movements` (no crea tablas de ventas, clientes ni compras).
  - Trazabilidad atómica y cero stock negativo: prohibido modificar `product_stock` fuera de una transacción que inserte simultáneamente en `inventory_movements` y verifique `quantity_after >= 0`.
  - RBAC en backend: `/api/inventory/**` es exclusivo de `ADMIN`; `OPERATOR` solo consulta existencias actuales (`currentStock` y `lowStock`) a través de `/api/products`, sin acceso al Kardex ni a costos/márgenes.

## Objetivos / No-Objetivos

**Objetivos (Goals):**
- Proveer persistencia `1:1` de existencias en unidad base (`product_stock`) con bloqueo pesimista por fila para evitar condiciones de carrera hacia stock negativo.
- Centralizar toda mutación de inventario en un único servicio transaccional (`InventoryService`) reutilizable sin cambios arquitectónicos por los Slices 4 (`EXCEL_IMPORT`), 5 (`SALE` / `CANCELLATION`) y 7 (`PURCHASE` / `CANCELLATION`).
- Enriquecer las lecturas de `/api/products` con `currentStock`, `lowStock` y filtro `?lowStock=true` sin introducir consultas N+1.
- Reemplazar por completo los datos simulados y textos de calibración en `/inventario`, e integrar el semáforo semántico de existencias (`StockBadge`) en `/catalogo` e `/inventario`.

**No-Objetivos (Non-Goals):**
- Movimientos automáticos de ventas, compras o importación Excel (sus `reference_type` quedan soportados en el esquema y enum, pero sus flujos se implementan en los Slices 4, 5 y 7).
- Calibración por peso o edición directa de stock desde el formulario de producto en `/catalogo`.

## Decisiones Técnicas

### 1. Esquema SQL (`V3__init_inventory.sql`) y Defensa en Profundidad
Ubicación: `backend/src/main/resources/db/migration/V3__init_inventory.sql`

- **`product_stock`:**
  - `id BIGSERIAL PRIMARY KEY`
  - `product_id BIGINT NOT NULL UNIQUE REFERENCES products (id)`
  - `quantity_base NUMERIC(14, 4) NOT NULL DEFAULT 0.0000 CHECK (quantity_base >= 0)`
  - `updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
- **`inventory_movements`:**
  - `id BIGSERIAL PRIMARY KEY`
  - `product_id BIGINT NOT NULL REFERENCES products (id)`
  - `user_id BIGINT NOT NULL REFERENCES users (id)`
  - `movement_type VARCHAR(20) NOT NULL CHECK (movement_type IN ('ENTRY', 'EXIT', 'ADJUSTMENT'))`
  - `reference_type VARCHAR(20) NOT NULL CHECK (reference_type IN ('SALE', 'PURCHASE', 'EXCEL_IMPORT', 'MANUAL', 'CANCELLATION'))`
  - `reference_id BIGINT NULL`
  - `quantity_base_signed NUMERIC(14, 4) NOT NULL CHECK (quantity_base_signed <> 0)`
  - `quantity_before NUMERIC(14, 4) NOT NULL CHECK (quantity_before >= 0)`
  - `quantity_after NUMERIC(14, 4) NOT NULL CHECK (quantity_after >= 0)`
  - `reason VARCHAR(500) NOT NULL`
  - `occurred_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
  - `CONSTRAINT chk_inventory_movements_balance CHECK (quantity_before + quantity_base_signed = quantity_after)`
- **Índices y *backfill*:**
  - `idx_inventory_movements_product_occurred` en `(product_id, occurred_at DESC, id DESC)` y `idx_inventory_movements_occurred` en `(occurred_at DESC, id DESC)` para consultas rápidas del Kardex.
  - *Backfill* atómico: `INSERT INTO product_stock (product_id, quantity_base) SELECT id, 0.0000 FROM products;` para que todo producto previo disponga de fila `1:1`.
- **Alternativa descartada:** Calcular el stock dinámicamente con `SUM(quantity_base_signed)` sin tabla `product_stock`. Se descartó porque `docs/context/02-modelo-datos.md` exige `product_stock` con `CHECK (quantity_base >= 0)`, porque encarece el filtro `?lowStock=true` en mostrador y porque contar con la fila `1:1` habilita bloqueo `SELECT ... FOR UPDATE` por producto.

### 2. Encapsulamiento Transaccional y Bloqueo Pesimista (`com.ferreteriavm.api.inventory`)
- **Protección de escritura:** La entidad `ProductStock` define su método `updateQuantityBase(BigDecimal)` con visibilidad de paquete (`package-private`). Ninguna clase fuera de `com.ferreteriavm.api.inventory` puede alterar el saldo directamente.
- **Inicialización `0.0000` al crear producto:** `ProductService.createProduct(...)` llama a `inventoryService.initializeZeroStock(savedProduct)` dentro de su `@Transactional`, insertando `product_stock(quantity_base = 0.0000)` sin generar movimientos artificiales en `inventory_movements`.
- **Bloqueo concurrente:** `ProductStockRepository` expone `@Lock(LockModeType.PESSIMISTIC_WRITE) Optional<ProductStock> findWithLockByProductId(Long productId)`. Antes de calcular `quantityBefore` y `quantityAfter`, `InventoryService` adquiere el lock sobre la fila (o la inicializa en `0.0000` si faltara), evitando que dos salidas simultáneas dejen stock negativo.
- **Contrato interno reutilizable:** `InventoryService` separa la fachada REST (`recordManualMovement`) de la operación núcleo transaccional (`applyMovement(Product, User, MovementType, ReferenceType, Long referenceId, BigDecimal quantityBaseSigned, String reason)`), lista para ser invocada por el importador Excel, el POS y Compras en los siguientes slices.
- **Auditoría:** Todo movimiento manual invoca `auditService.log(...)` en la misma transacción con `entityType = "PRODUCT_STOCK"`, `entityId = product.getId()`, `action = "MANUAL_" + movementType.name()`, `oldValues = { quantityBase: before }`, `newValues = { quantityBase: after, quantityBaseSigned, movementId, referenceType: "MANUAL" }` y `reason`.

### 3. Reglas de Conversión de Presentaciones, `allows_fraction` y Modos de Movimiento
- **Validación de decimales (`hasFractionalPart`):** Se evalúa `value.stripTrailingZeros().scale() > 0`. Si la unidad evaluada tiene `allowsFraction == false`, se lanza `BusinessException` (`400 Bad Request`).
- **`ENTRY` y `EXIT`:**
  - Exigen `quantity > 0`.
  - Si `productUnitId == null`: usa la unidad base del producto (`product.getBaseUnit()`), valida `allowsFraction` y toma `quantityBase = quantity.setScale(4, RoundingMode.HALF_UP)`.
  - Si `productUnitId != null`: busca la presentación con `findByIdAndProductId(productUnitId, productId)` (`404` o `400` si no pertenece al producto), valida `productUnit.isAllowsFraction()` sobre `quantity`, calcula `quantityBase = quantity.multiply(productUnit.getConversionFactorToBase()).setScale(4, RoundingMode.HALF_UP)` y valida adicionalmente `product.getBaseUnit().isAllowsFraction()` sobre `quantityBase`.
  - `ENTRY` aplica `+quantityBase`; `EXIT` aplica `-quantityBase` y verifica `quantityBefore.add(signed).compareTo(BigDecimal.ZERO) >= 0` (si es `< 0`, lanza `BusinessException` con `400 Bad Request`).
- **`ADJUSTMENT` (conteo físico):**
  - Opera exclusivamente en unidad base (`productUnitId` debe ser `null`; si se envía, responde `400 Bad Request` para evitar errores de conteo cruzado).
  - Exige `quantity >= 0` (existencia física real contada), valida `product.getBaseUnit().isAllowsFraction()` sobre `quantity` y calcula `quantityBaseSigned = counted.subtract(quantityBefore)`.
  - Si `quantityBaseSigned.compareTo(BigDecimal.ZERO) == 0`, rechaza con `400 Bad Request` indicando que el conteo coincide con el stock actual.
- **Motivo (`reason`):** Obligatorio (`@NotBlank`). Si el cliente envía observación adicional opcional (`note`), se normaliza concatenando `reason + ": " + note` (recortado a 500 caracteres).

### 4. Enriquecimiento de Catálogo (`ProductService`) sin Consultas N+1
- En `ProductService.listProducts(...)` se agrega el parámetro `Boolean lowStock`.
  - Cuando `Boolean.TRUE.equals(lowStock)`, la `Specification<Product>` añade una subconsulta correlacionada sobre `ProductStock` verificando `coalesce(ps.quantityBase, 0) <= root.get("minimumStock")`.
  - Para construir la lista de `ProductResponse`, se consulta en bloque `productStockRepository.findByProductIdIn(productIds)` en un `Map<Long, BigDecimal>` (con fallback `0.0000`), evitando consultas N+1.
- `ProductResponse` añade dos campos públicos para ambos roles (`ADMIN` y `OPERATOR`):
  - `BigDecimal currentStock` (`NUMERIC(14,4)`)
  - `boolean lowStock` (`currentStock.compareTo(product.getMinimumStock()) <= 0`)
- La proyección de seguridad se mantiene intacta: `OPERATOR` sigue recibiendo `null` en `referenceUnitCostBaseUsd`, `markupPct` y `effectiveMarkupPct`.

### 5. Contratos REST y Seguridad (`SecurityConfig`)
- Regla en `SecurityConfig`: `.requestMatchers("/api/inventory/**").hasRole("ADMIN")` + `@PreAuthorize("hasRole('ADMIN')")` en `InventoryController`.
- Endpoints:
  - `POST /api/inventory/movements` (`201 Created`):
    - Request: `{ productId, movementType: "ENTRY" | "EXIT" | "ADJUSTMENT", productUnitId?: number | null, quantity: BigDecimal, reason: string, note?: string | null }`
    - Response (`InventoryMovementResponse`): `{ id, productId, productCode, productName, baseUnitAbbreviation, movementType, referenceType, referenceId, quantityBaseSigned, quantityBefore, quantityAfter, reason, userId, userFullName, occurredAt }`
  - `GET /api/inventory/movements?q=&productId=&movementType=&referenceType=&from=&to=` (`200 OK`): lista de `InventoryMovementResponse` ordenada por `occurredAt DESC, id DESC`.
  - `GET /api/inventory/low-stock` (`200 OK`): lista de `LowStockAlertResponse` (`productId`, `productCode`, `productName`, `categoryName`, `baseUnitAbbreviation`, `currentStock`, `minimumStock`, `outOfStock`) para productos activos con `currentStock <= minimumStock`, ordenados por `outOfStock DESC, productName ASC`.

### 6. Diseño Frontend (`StockBadge`, `/inventario` y `/catalogo`)
- **`frontend/src/components/app/StockBadge.tsx`:**
  - Sólo era importado por `inventario.tsx`. Se actualiza para recibir `{ currentStock: number; minimumStock: number; unitAbbreviation: string }` y aplicar estrictamente la paleta semántica de `04-guia-ui-lovable.md`:
    - `currentStock === 0`: rojo peligro (`text-red-600`, punto `bg-red-600`).
    - `0 < currentStock <= minimumStock`: ámbar advertencia (`text-amber-700`, punto `bg-amber-500`) para no confundirse con el naranja primario V&M (`orange-600`).
    - `currentStock > minimumStock`: verde éxito (punto `bg-emerald-600`).
- **`frontend/src/routes/inventario.tsx`:**
  - Mantiene el guard `<AdminOnly>`.
  - Elimina `useStore()` y toda mención a *"calibración"*.
  - Se estructura con:
    1. **Panel superior de Alertas de stock bajo** (`useQuery(["inventory-low-stock"])`): badges interactivos (rojos para agotados, ámbar para stock bajo) que al hacer clic preseleccionan el producto en el formulario de movimiento.
    2. **Tarjeta de Movimiento manual** (`Entrada` → `ENTRY`, `Salida` → `EXIT`, `Fijar conteo` → `ADJUSTMENT`): buscador/selector de producto activo, indicador de existencia actual con `StockBadge`, selector de unidad (unidad base o `product_units` cuando el modo es `Entrada`/`Salida`), input numérico con `step` dinámico (`"1"` si `!allowsFraction`, `"0.0001"` si `allowsFraction`), motivo obligatorio + observación opcional, cálculo en vivo `antes → después` con alerta roja si el saldo quedaría `< 0` o tiene decimales inválidos, y `useMutation` que invalida `["inventory-movements"]`, `["inventory-low-stock"]` y `["catalog-products"]`.
    3. **Tarjeta de Kardex de movimientos** (`useQuery(["inventory-movements", filters])`): búsqueda por producto (`q`), filtros por tipo (`Todos`, `Entradas`, `Salidas`, `Ajustes`) y por origen (`Todos`, `Manual`, `Compra`, `Venta`, `Importación Excel`, `Anulación`), mostrando fecha/hora, código y nombre, tipo/origen, saldo anterior, variación con signo (`+` esmeralda / `-` rojo), saldo resultante, usuario y motivo.
- **`frontend/src/routes/catalogo.tsx`:**
  - Agrega el botón de filtro rápido `"Stock bajo"` (`lowStock: onlyLowStock ? true : null` en `fetchProducts`) y la columna `Existencia` usando `StockBadge` tanto para `ADMIN` como para `OPERATOR`.
  - Mantiene intactos `StoreProvider` y las rutas de slices pendientes (`pos.tsx`, `importar.tsx`, `compras.tsx`, `index.tsx`).

## Riesgos / Trade-offs
- **[Riesgo] Condición de carrera en salidas simultáneas del mismo producto** → **Mitigación:** Bloqueo `LockModeType.PESSIMISTIC_WRITE` sobre la fila `product_stock` dentro de `@Transactional`, respaldado además por `CHECK (quantity_base >= 0)` y `CHECK (quantity_after >= 0)` en PostgreSQL.
- **[Riesgo] Diferencias de dialecto entre H2 (tests) y PostgreSQL 16 (local/producción) en constraints o bloqueos** → **Mitigación:** Usar DDL ANSI/PostgreSQL estándar compatible con H2 `MODE=PostgreSQL` (igual que en `V1` y `V2`) y validar tanto con `mvn test` como arrancando contra PostgreSQL local con `ddl-auto=validate`.
- **[Riesgo] Ruptura de mocks existentes en `frontend/src/test/catalog.test.tsx` al añadir `currentStock` y `lowStock` a `ProductDto`** → **Mitigación:** Actualizar los fixtures de `catalog.test.tsx` para incluir `currentStock` y `lowStock` y añadir aserciones explícitas sobre la nueva columna `Existencia` y el filtro `"Stock bajo"`.

## Plan de Migración
1. Al iniciar Spring Boot, Flyway ejecuta automáticamente `V3__init_inventory.sql`, creando `product_stock` e `inventory_movements` y poblando `0.0000` para cualquier producto existente en `products`.
2. En caso de rollback durante desarrollo antes de confirmar ventas/compras, basta con revertir las tablas `inventory_movements` y `product_stock` y la versión `3` de `flyway_schema_history` (no altera columnas existentes de `V1` ni `V2`).
