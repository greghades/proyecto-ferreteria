# excel-bulk-import Specification

## Purpose

Define la importación masiva auditable de productos desde archivos `.xlsx` y `.csv` (soportando tanto la plantilla oficial descargable como la pestaña `ventas` del Excel actual del cliente), con previsualización y validación fila por fila, deduplicación por código y por nombre normalizado para filas sin código, asociación estricta con categorías, unidades, precios exactos con `BigDecimal`, existencias iniciales vía `inventory_movements` (`EXCEL_IMPORT`), persistencia de lotes (`import_batches` / `import_batch_items`), auditoría y control de acceso exclusivo para `ADMIN`.

## Requirements

### Requirement: Descarga de plantilla oficial y análisis tolerante de archivos Excel y CSV
El sistema SHALL proveer la descarga de una plantilla oficial reducida en formato `.xlsx` (hoja `ventas`) y `.csv` con las 5 columnas esenciales alineadas al Excel del cliente (`codigo`, `Productos`, `compra`, `oferta $`, `venta bcv`), y SHALL analizar en `POST /api/imports/preview` tanto dicha plantilla como la pestaña `ventas` del Excel real del cliente (aceptando también de forma opcional `categoria`, `unidad_base`, `margen_pct`, `stock_inicial` y `stock_minimo`), detectando encabezados, alias de columnas (`Productos`, `compra`, `oferta $`, `venta bcv`, etc.), fórmulas evaluadas y códigos numéricos sin alterar la base de datos, e ignorando columnas operativas/calculadas (`utilidad`, `bcv dia`, `bcv $`, `total bs`, `venta en $`, `total $ bcv`).

#### Scenario: Descarga de plantilla oficial en XLSX y CSV por ADMIN
- **WHEN** un `ADMIN` solicita `GET /api/imports/template?format=xlsx` o `GET /api/imports/template?format=csv`
- **THEN** el backend responde `200 OK` con el archivo descargable (hoja `ventas` en `.xlsx`) conteniendo exactamente los 5 encabezados reducidos (`codigo`, `Productos`, `compra`, `oferta $`, `venta bcv`) y filas de ejemplo ilustrativas

#### Scenario: Previsualización directa de un libro XLSX con múltiples pestañas y columnas del Excel real
- **WHEN** un `ADMIN` envía `POST /api/imports/preview` con un `.xlsx` que contiene la pestaña `ventas` con encabezados `codigo`, `Productos `, ` compra`, `utilidad`, `oferta $`, `venta bcv` (con fórmula Excel `=+D2+C2`), `bcv dia`, `bcv $`, `total bs`, `venta en $`, `total $ bcv`, incluyendo un código numérico `10016` y una fila sin código
- **THEN** el backend selecciona automáticamente la pestaña `ventas` (exponiendo además `availableSheets`), evalúa las fórmulas con `BigDecimal`, formatea el código numérico como `"10016"` sin `.0`, mapea `Productos` a `name`, `compra` a costo base (6 decimales), `venta bcv` a `salePrice` (4 decimales) y `oferta $` a `offerPriceUsd`, ignora `utilidad`, `bcv dia`, `bcv $`, `total bs`, `venta en $`, `total $ bcv` y filas completamente vacías, y responde `200 OK` sin escribir en la base de datos

#### Scenario: Rechazo de archivo vacío, formato no soportado o sin columna de nombre
- **WHEN** un `ADMIN` envía a `/api/imports/preview` un archivo que no es `.xlsx`/`.csv`, está vacío o carece de una columna reconocible para `nombre`
- **THEN** el backend responde `400 Bad Request` con un mensaje descriptivo del problema

### Requirement: Validación fila por fila, deduplicación estricta y asociación con maestros del esquema
El sistema SHALL clasificar cada fila no vacía en `READY`, `READY_PRICE_PENDING`, `SKIPPED_DUPLICATE` o `ERROR`, prohibiendo sobrescribir productos existentes, asociando categorías y unidades con integridad referencial y aplicando las reglas de `ProductPricingCalculator` y `allows_fraction` (sobre `stock_inicial` y `stock_minimo`) con `BigDecimal` (sin `float`/`double`).

#### Scenario: Omisión de duplicados por código existente o repetido en el mismo archivo
- **WHEN** el archivo contiene una fila con `codigo = "ALGX800"` que ya existe en `products`, o contiene dos filas con el mismo código `"NUEVO-01"`
- **THEN** el backend clasifica la fila coincidente en BD y la segunda aparición en el archivo como `SKIPPED_DUPLICATE` con el motivo exacto, conservando intacto el producto existente en BD

#### Scenario: Omisión de duplicados por nombre normalizado cuando la fila no tiene código
- **WHEN** una fila viene con `codigo` vacío y su `nombre` coincide exactamente (tras `trim`, colapso de espacios múltiples y comparación sin distinción de mayúsculas/minúsculas) con un producto ya existente en `products` o con una fila previa sin código del mismo archivo
- **THEN** el backend clasifica la fila como `SKIPPED_DUPLICATE` para evitar duplicar productos sin código al reimportar

#### Scenario: Asociación de categoría, unidad base, stock mínimo por defecto y carga en dos tiempos (Precio pendiente)
- **WHEN** una fila válida omite `categoria`, `unidad_base`, `costo_usd`, `margen_pct`, `precio_venta_usd`, `stock_inicial` y `stock_minimo`
- **THEN** el sistema resuelve `categoria = "General"`, `unidad_base = "Unidad"` (`UND`), `referenceUnitCostBaseUsd = 0.000000`, `markupPct = 40.0000`, `salePrice = 0.0000`, `minimumStock = 5.0000`, `initialStock = 0.0000` y clasifica la fila como `READY_PRICE_PENDING`

#### Scenario: Detección de categoría nueva, omisión de oferta inválida con aviso y rechazo de unidad/stock inválido
- **WHEN** una fila trae una categoría nueva `"Cerrajería"` que no existe en `categories`
- **THEN** la previsualización la marca como categoría nueva a crear al confirmar sin fallar
- **WHEN** una fila trae `oferta $ >= venta bcv` (o `oferta $ > 0` cuando el precio regular está pendiente)
- **THEN** el backend **no rechaza la fila**, omite `offerPriceUsd` (`null`), clasifica la fila como válida (`READY` o `READY_PRICE_PENDING`) e incluye un mensaje de aviso explicando por qué se omitió la oferta
- **WHEN** una fila trae una `unidad_base` que no coincide con ninguna unidad ni abreviatura en `units`, o trae `stock_inicial = 1.5` o `stock_minimo = 1.5` para una unidad con `allows_fraction = false` (ej. `UND` o `GAL`), o trae `stock_inicial < 0`, o trae `oferta $ <= 0`
- **THEN** el backend clasifica únicamente esa fila como `ERROR` con su detalle específico sin invalidar el resto de filas válidas del archivo

### Requirement: Confirmación transaccional atómica, stock inicial auditable y trazabilidad de lotes
El sistema SHALL ejecutar `POST /api/imports/confirm` dentro de una única transacción `@Transactional`, insertando las categorías nuevas requeridas y todas las filas válidas (`READY` y `READY_PRICE_PENDING`), generando códigos internos `INT-XXXX` cuando falten, inicializando `product_stock`, registrando movimientos `ENTRY` con `reference_type = 'EXCEL_IMPORT'` y `reference_id = import_batches.id` únicamente cuando `stock_inicial > 0`, y persistiendo `import_batches`, `import_batch_items` y `audit_logs`.

#### Scenario: Confirmación exitosa de lote mixto con filas válidas, precio pendiente, duplicados y errores
- **WHEN** un `ADMIN` envía `POST /api/imports/confirm` con un archivo que contiene filas válidas (una con `stock_inicial = 15` y otra con `stock_inicial = 0` y precio pendiente), una fila duplicada y una fila con error
- **THEN** el backend crea el lote en `import_batches`, crea únicamente los productos válidos (autogenerando `INT-XXXX` para los que no tenían código), inicializa `product_stock` para cada uno, inserta un movimiento `ENTRY` (`referenceType = "EXCEL_IMPORT"`, `referenceId = batch.id`) en `inventory_movements` únicamente para el producto con `stock_inicial = 15`, omite las filas duplicadas y con error registrando cada resultado en `import_batch_items`, guarda el evento en `audit_logs` y responde `201 Created` con el resumen completo del lote

#### Scenario: Rechazo de confirmación cuando no existe ninguna fila válida
- **WHEN** un `ADMIN` intenta confirmar un archivo donde todas las filas son `SKIPPED_DUPLICATE` o `ERROR`
- **THEN** el backend responde `400 Bad Request` y no crea productos ni movimientos de inventario

#### Scenario: Consulta de historial y detalle de lotes importados
- **WHEN** un `ADMIN` solicita `GET /api/imports/batches` o `GET /api/imports/batches/{id}`
- **THEN** el backend responde `200 OK` con los lotes ordenados del más reciente al más antiguo y el detalle trazable por fila (`import_batch_items`) incluyendo `productId` y `resolvedCode` de cada producto importado

### Requirement: Control de acceso exclusivo ADMIN en importación masiva
El sistema SHALL restringir todos los endpoints bajo `/api/imports/**` exclusivamente al rol `ADMIN`, rechazando con `403 Forbidden` cualquier petición de un usuario con rol `OPERATOR`.

#### Scenario: Bloqueo de endpoints de importación para OPERATOR
- **WHEN** un usuario autenticado con rol `OPERATOR` envía peticiones a `GET /api/imports/template`, `POST /api/imports/preview`, `POST /api/imports/confirm` o `GET /api/imports/batches`
- **THEN** el backend responde `403 Forbidden` y no ejecuta ninguna lectura ni escritura de importación
