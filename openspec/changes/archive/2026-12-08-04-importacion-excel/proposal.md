# Propuesta: 04-importacion-excel (Importación Masiva desde Excel/CSV con Trazabilidad de Lotes, Previsualización y Stock Inicial Auditable)

## Por qué
El catálogo actual del cliente vive en el archivo Excel `ventas 2026 copia.xlsx` (~563 productos en la pestaña `ventas`, de los cuales ~437 no tienen código, sin categorías ni existencias y con columnas calculadas por fórmulas como `compra`, `venta bcv` y `oferta $`). Cargar cientos de productos manualmente en `/catalogo` es lento y propenso a errores, mientras que la ruta `/importar` heredada de Lovable opera con datos simulados en memoria (`useStore()`), rechaza filas sin código, intenta sobrescribir productos existentes y carece de trazabilidad en PostgreSQL. Este slice habilita una importación real, segura y auditable (solo `ADMIN`) capaz de absorber la mayor cantidad de productos válidos tanto desde la plantilla oficial como desde el Excel actual del cliente, asociando correctamente categorías, unidades, precios, existencias y lotes en nuestro esquema de datos.

## Qué cambia
1. **Migración Flyway (`V4__init_excel_import.sql`):**
   - Creación únicamente de las tablas de trazabilidad de importación: `import_batches` (cabecera del lote: usuario, nombre de archivo, hoja procesada, contadores de filas válidas/omitidas/precio pendiente/errores/categorías creadas, fecha) e `import_batch_items` (detalle por fila: número de fila, estado `IMPORTED` | `SKIPPED_DUPLICATE` | `ERROR`, código crudo y resuelto, `product_id` FK nullable, nombre, categoría, unidad base, costo/precio/oferta/stock inicial, `price_pending` y mensaje detallado).
   - Esto provee un `reference_id` real (`import_batches.id`) para los movimientos de inventario con `reference_type = 'EXCEL_IMPORT'` en `inventory_movements`, cerrando la trazabilidad polimórfica exigida en `docs/context/02-modelo-datos.md`.
2. **Backend (`com.ferreteriavm.api.importing` + Apache POI en `pom.xml`):**
   - Dependencia `org.apache.poi:poi-ooxml` para leer `.xlsx` reales (incluyendo fórmulas evaluadas y códigos numéricos sin `.0`) y generar la plantilla oficial descargable (`.xlsx` y `.csv`).
   - **Parser inteligente multi-formato:** soporta la **plantilla oficial reducida** alineada al cliente (`codigo`, `Productos`, `compra`, `oferta $`, `venta bcv`, con pestaña `ventas` en `.xlsx`) y la **pestaña `ventas` del Excel real del cliente** mediante detección automática de hoja/encabezados (priorizando `ventas`), selector de hoja (`sheetName` opcional), mapeo flexible de alias (`Productos`/`nombre`/`producto`, `compra`/`costo_usd`, `oferta $`/`oferta_usd`, `venta bcv`/`precio_venta_usd`, además de soportar opcionalmente `categoria`, `unidad_base`, `margen_pct`, `stock_inicial`, `stock_minimo`), descarte silencioso de columnas operativas/calculadas (`utilidad`, `bcv dia`, `bcv $`, `total bs`, `venta en $`, `total $ bcv`) y limpieza segura de formatos numéricos con `BigDecimal` (prohibido `float`/`double`).
   - **Validación, deduplicación y asociación estricta con el esquema:**
     - **Códigos:** normalización a mayúsculas; autogeneración secuencial `INT-XXXX` (`product_internal_code_seq`) cuando viene vacío.
     - **Duplicados (solo altas nuevas, nunca sobrescribe):** si trae código y ya existe en `products` (o se repite en el archivo) → `SKIPPED_DUPLICATE`; si viene **sin código** y ya existe en `products` (o apareció antes en el archivo) un producto con el **mismo nombre exacto normalizado** (trim, espacios colapsados, case-insensitive) → `SKIPPED_DUPLICATE`.
     - **Categorías:** vacía → `"General"`; texto nuevo → se crea automáticamente al confirmar (previsualizada como `"Categoría nueva"`).
     - **Unidades base:** vacía → `"Unidad"` (`UND`); texto → asociación por nombre, abreviatura o alias común contra `units`; si no existe en `units`, la fila se marca `ERROR` (evitando crear unidades sin definir `allows_fraction`).
     - **Precios, oferta y "Precio pendiente":** reutiliza `ProductPricingCalculator` (costo 6 dec, margen default `40.0000%`, precio manual sin sobrescribir margen, `minimum_stock` default **`5.0000`** si viene vacío). Si `oferta $ >= venta bcv` (o si el precio regular está pendiente), **omite `offer_price_usd` (`null`) e importa el producto con aviso descriptivo** para no perder filas válidas del Excel real. Si costo y precio venta son `0` o vacíos, crea el producto marcado como `"Precio pendiente"` (`sale_price = 0.0000`).
     - **Stock inicial auditable:** inicializa `product_stock` en `0.0000` vía `InventoryService.initializeZeroStock`; si `stock_inicial > 0`, valida `baseUnit.isAllowsFraction()` y registra movimiento `ENTRY` (`reference_type = 'EXCEL_IMPORT'`, `reference_id = batch.getId()`) vía `InventoryService.applyMovement` en la misma transacción `@Transactional`.
   - **Endpoints exclusivos `ADMIN` (`/api/imports/**`):**
     - `GET /api/imports/template?format=xlsx|csv` (descarga de plantilla oficial con ejemplos y encabezados limpios).
     - `POST /api/imports/preview` (`multipart/form-data`, `file` + `sheetName` opcional; no escribe en BD, devuelve hojas disponibles, mapeo detectado, resumen de contadores y detalle fila por fila).
     - `POST /api/imports/confirm` (`multipart/form-data`, `file` + `sheetName` opcional; revalida y ejecuta inserción atómica `@Transactional` de filas válidas, omitiendo duplicados/errores, guardando `import_batches`, `import_batch_items`, `inventory_movements` y `audit_logs`).
     - `GET /api/imports/batches` y `GET /api/imports/batches/{id}` (historial y detalle auditable de lotes importados).
3. **Frontend (`frontend/src/routes/importar.tsx` y `frontend/src/services/api.ts`):**
   - Migrar `/importar` (ruta exclusiva `<AdminOnly>`) a la API real eliminando `useStore()` y el archivo simulado de prueba.
   - Flujo en 3 pasos: (1) **Subir archivo** (`.xlsx`/`.csv`) + botones para descargar plantilla oficial `.xlsx` o `.csv`, (2) **Vista previa** con selector de hoja (si el `.xlsx` tiene varias pestañas), resumen de badges (válidos, precio pendiente, duplicados omitidos, errores, categorías nuevas), filtros por estado y tabla detallada con código resuelto/autogenerado y motivos, (3) **Confirmación** con resumen del lote creado (`batchId`), enlaces a `/catalogo` e `/inventario`, más pestaña/sección de **Historial de importaciones** para trazabilidad.

## Capacidades (Specs)

### New Capabilities
- `excel-bulk-import`: Descarga de plantilla oficial `.xlsx`/`.csv`, análisis y previsualización tolerante de archivos `.xlsx`/`.csv` (incluyendo pestaña `ventas` del Excel real), deduplicación por código y por nombre normalizado cuando falta código, asociación con `categories`/`units`/`products`/`product_stock`/`inventory_movements` (`EXCEL_IMPORT`), persistencia auditable de lotes (`import_batches`, `import_batch_items`, `audit_logs`) y RBAC exclusivo `ADMIN`.
- `ui-excel-import`: Pantalla `/importar` exclusiva para `ADMIN` conectada a la API real (sin `useStore()` ni datos simulados), con descarga de plantillas, wizard de 3 pasos (Subir → Previsualizar con selector de hoja y filtros → Confirmar) e historial de lotes importados.

## Fuera de Alcance (estricto en este slice)
- **Actualización o sobrescritura masiva de productos existentes:** El MVP prohíbe sobrescribir productos vía Excel (`docs/context/01-reglas-negocio.md` §5); toda coincidencia duplicada se omite.
- **Importación de presentaciones múltiples (`product_units`) desde Excel:** Las presentaciones secundarias se configuran en `/catalogo`.
- **Importación de pestañas `x cobrar` (CxC) o `cierres` (Caja):** Corresponden a los Slices 5 y 6.
- **Bloqueo de venta en POS para productos con `"Precio pendiente"`:** El flag `pricePending` queda persistido (`sale_price = 0.0000`) y visible en catálogo/importación; la regla de bloqueo en el carrito POS se aplica en el Slice 5 (`05-pos-contado-caja`).

## Impacto
- **Base de datos:** Nueva migración `backend/src/main/resources/db/migration/V4__init_excel_import.sql` (`import_batches`, `import_batch_items`).
- **Backend:** Dependencia `org.apache.poi:poi-ooxml` en `backend/pom.xml`, nuevo paquete `com.ferreteriavm.api.importing`, actualización puntual en `SecurityConfig` (`/api/imports/**` → `ADMIN`), método de apoyo en `ProductRepository`/`UnitRepository` y suite `ExcelImportIntegrationTest`.
- **Frontend:** Ampliación de `frontend/src/services/api.ts` (peticiones multipart + descarga de archivos + tipos de importación), migración completa de `frontend/src/routes/importar.tsx` y nueva suite `frontend/src/test/import.test.tsx`.
