# Propuesta: 03-inventario-movimientos (Control de Inventario, Movimientos Manuales, Cero Stock Negativo, Kardex y Alertas)

## Por qué
Aunque el catálogo maestro y el cálculo bimoneda ya persisten en PostgreSQL tras el Slice 2, el sistema aún no cuenta con tablas reales de existencias (`product_stock`) ni trazabilidad de movimientos (`inventory_movements`), por lo que `/inventario` continúa operando con datos simulados en memoria y el buscador de mostrador (`/catalogo`) aún no refleja existencias reales ni alertas de stock bajo. Este slice es la base transaccional indispensable antes de habilitar la importación masiva con stock inicial (Slice 4), las ventas en POS (Slice 5) y las compras a proveedores (Slice 7).

## Qué cambia
1. **Migración Flyway (`V3__init_inventory.sql`):**
   - Creación únicamente de las 2 tablas del módulo de inventario: `product_stock` (relación `1:1` con `products`, `NUMERIC(14,4)`, `CHECK (quantity_base >= 0)`) e `inventory_movements` (`ENTRY` | `EXIT` | `ADJUSTMENT`, `reference_type` en `SALE` | `PURCHASE` | `EXCEL_IMPORT` | `MANUAL` | `CANCELLATION`, `quantity_base_signed`, `quantity_before >= 0`, `quantity_after >= 0` y `CHECK (quantity_before + quantity_base_signed = quantity_after)`).
   - Inicialización (*backfill*) en `0.0000` dentro de `product_stock` para todos los productos existentes en `products`.
2. **Backend (`com.ferreteriavm.api.inventory` + enriquecimiento de `catalog`):**
   - Servicio transaccional centralizado (`InventoryService`) con bloqueo pesimista (`PESSIMISTIC_WRITE`) sobre `product_stock`: prohíbe editar existencias directamente, inserta siempre en `inventory_movements` y actualiza `product_stock` en la misma transacción `@Transactional`, rechazando con `400 Bad Request` cualquier operación que deje `quantity_after < 0` o sin variación (`quantity_base_signed == 0`).
   - Registro de movimientos manuales (`POST /api/inventory/movements`, exclusivo `ADMIN`, `reference_type = 'MANUAL'`): soporta entradas (`ENTRY`), salidas (`EXIT`) y ajustes por conteo físico (`ADJUSTMENT`), conversión opcional desde presentaciones (`product_units`) para entradas/salidas, validación estricta de `allows_fraction` antes de aceptar decimales, motivo obligatorio y registro en `audit_logs`.
   - Consulta de Kardex (`GET /api/inventory/movements`, exclusivo `ADMIN`) filtrable por producto (`productId` o texto `q` código/nombre), tipo (`movementType`), origen (`referenceType`) y rango de fechas, más endpoint de alertas de stock bajo (`GET /api/inventory/low-stock`, exclusivo `ADMIN`).
   - Integración con catálogo (`ProductService` / `ProductResponse`): inicializar `product_stock` en `0.0000` al crear productos nuevos y exponer `currentStock` (`NUMERIC(14,4)`), `lowStock` (`currentStock <= minimumStock`) y el filtro `?lowStock=true` en `GET /api/products` tanto para `ADMIN` como para `OPERATOR` (manteniendo ocultos costos y márgenes al `OPERATOR`).
3. **Frontend (`frontend/src/routes/inventario.tsx`, `frontend/src/routes/catalogo.tsx` y `frontend/src/services/api.ts`):**
   - Conectar `/inventario` (ruta exclusiva `ADMIN`) a la API real de Spring Boot eliminando el uso de datos simulados de `useStore()` y cualquier referencia a *"calibración por peso"* (Fuera de Alcance).
   - Formulario de movimientos manuales (`Entrada`, `Salida`, `Ajuste por conteo físico`) con selector/buscador de producto, selector de unidad base o presentación (`product_units`), validación de decimales según `allowsFraction`, previsualización `antes → después`, motivo obligatorio, panel de alertas de stock bajo/agotado y tabla de Kardex filtrable.
   - Incorporar en `/catalogo` la columna de `Existencia` con semáforo semántico (`0` en rojo peligro, `<= minimumStock` en ámbar advertencia, `> minimumStock` en verde éxito) y el filtro rápido `"Stock bajo"` visible para `ADMIN` y `OPERATOR`.

## Capacidades (Specs)

### New Capabilities
- `inventory-stock-movements`: Control transaccional de `product_stock` e `inventory_movements` (`ENTRY`, `EXIT`, `ADJUSTMENT`), conversión por presentaciones y validación de `allows_fraction`, bloqueo estricto de stock negativo (`quantity_base >= 0`), kardex filtrable, alertas de stock bajo, auditoría en `audit_logs` y RBAC (`ADMIN` exclusivo para movimientos manuales y kardex).
- `ui-inventory-kardex`: Pantalla `/inventario` exclusiva para `ADMIN` conectada a la API real (sin datos simulados ni calibración por peso), con registro de entradas/salidas/ajustes manuales, alertas de stock bajo y consulta filtrable de Kardex.

### Modified Capabilities
- `catalog-products-pricing`: Inicialización de `product_stock` en `0.0000` al crear productos y exposición de `currentStock`, `lowStock` y filtro `?lowStock=true` en `/api/products` para `ADMIN` y `OPERATOR` (conservando el ocultamiento de costos y márgenes al `OPERATOR`).
- `ui-catalog-search`: Visualización de columna `Existencia` con indicador semántico de stock (`0` agotado, stock bajo en ámbar, saludable en verde) y filtro rápido `"Stock bajo"` en `/catalogo` para `ADMIN` y `OPERATOR`.

## Fuera de Alcance (estricto en este slice)
- **Calibración por peso para tornillería:** Estrictamente fuera de alcance del MVP (`docs/context/01-reglas-negocio.md`).
- **Importación masiva desde Excel (`EXCEL_IMPORT`):** Slice 4 (`04-importacion-excel`).
- **Descuento automático de stock por ventas (`SALE`) y reversión por anulación (`CANCELLATION`):** Slice 5 (`05-pos-contado-caja`).
- **Ingreso automático de stock por compras a proveedores (`PURCHASE`):** Slice 7 (`07-compras-cxp`).
- **Edición de stock inicial dentro del modal de `/catalogo`:** Todo cambio de existencias debe pasar explícitamente por movimientos auditables en `/inventario` (o futuros flujos transaccionales de importación/ventas/compras).

## Impacto
- **Base de datos:** Nueva migración `backend/src/main/resources/db/migration/V3__init_inventory.sql`.
- **Backend:** Nuevo paquete `com.ferreteriavm.api.inventory`, actualización puntual de `ProductService`/`ProductResponse`/`SecurityConfig` y nuevas pruebas de integración (`InventoryIntegrationTest` + ajuste de `CatalogIntegrationTest`).
- **Frontend:** Ampliación de `frontend/src/services/api.ts`, migración completa de `frontend/src/routes/inventario.tsx` a TanStack Query + API real, actualización de `frontend/src/components/app/StockBadge.tsx` y `frontend/src/routes/catalogo.tsx`, y nuevas pruebas en `frontend/src/test/inventory.test.tsx` y `frontend/src/test/catalog.test.tsx`.
