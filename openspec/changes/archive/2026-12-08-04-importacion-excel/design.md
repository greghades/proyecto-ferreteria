# Diseño Técnico: 04-importacion-excel

## Contexto
- Tras los Slices 1, 2 y 3 existen en PostgreSQL las tablas de seguridad/tasas/auditoría (`V1`), catálogo/categorías/unidades/productos/presentaciones (`V2`) e inventario (`product_stock` e `inventory_movements` en `V3`), incluyendo el núcleo transaccional `InventoryService.applyMovement(..., MovementReferenceType.EXCEL_IMPORT, referenceId, ...)`.
- El diagnóstico real del cliente (`docs/context/03-excel-cliente.md`) muestra que `ventas 2026 copia.xlsx` tiene 10 pestañas, con ~563 productos en la pestaña `ventas`, ~437 filas sin código, fórmulas (`= compra + utilidad`), sin categorías ni stock y con columna `oferta $`.
- **Invariantes del dominio aplicables:**
  - Precisión exacta: `BigDecimal` en Java y `NUMERIC` en PostgreSQL (`NUMERIC(16,6)` costo, `NUMERIC(8,4)` margen, `NUMERIC(14,4)` precios y stock). Prohibido `float`/`double`.
  - Cero stock negativo y trazabilidad obligatoria: ningún producto recibe stock inicial mutando `product_stock` directamente; todo `stock_inicial > 0` pasa por `InventoryService.applyMovement(...)` con `MovementType.ENTRY`, `MovementReferenceType.EXCEL_IMPORT` y `referenceId = import_batches.id`.
  - Solo altas nuevas: prohibido sobrescribir productos existentes; los duplicados se omiten con trazabilidad explícita.
  - RBAC en backend: `/api/imports/**` es exclusivo del rol `ADMIN`.

## Objetivos / No-Objetivos

**Objetivos (Goals):**
- Absorber la mayor cantidad posible de productos válidos tanto desde la plantilla oficial descargable (`.xlsx`/`.csv`) como directamente desde la pestaña `ventas` del Excel actual del cliente, sin perder filas válidas por fórmulas, formatos de moneda o filas vacías/separadores.
- Garantizar trazabilidad completa en PostgreSQL mediante `import_batches` e `import_batch_items`, vinculando cada producto importado (`product_id`) y cada movimiento inicial de inventario (`inventory_movements.reference_id = import_batches.id`).
- Prevenir duplicados tanto por `codigo` como por `nombre` normalizado cuando la fila carece de código (tanto contra BD como dentro del mismo archivo).
- Reemplazar por completo los datos simulados de `frontend/src/routes/importar.tsx` por un wizard de 3 pasos conectado a la API real + historial de importaciones.

**No-Objetivos (Non-Goals):**
- Actualización masiva de productos existentes vía Excel (solo altas nuevas).
- Importación de presentaciones secundarias (`product_units`), cuentas por cobrar (`x cobrar`) o cierres diarios (`cierres`).
- Bloqueo de productos con `"Precio pendiente"` en el carrito del POS (se aplica en el Slice 5).

## Decisiones Técnicas

### 1. Esquema SQL (`V4__init_excel_import.sql`) y Trazabilidad de Lotes
Ubicación: `backend/src/main/resources/db/migration/V4__init_excel_import.sql`

- **`import_batches`:**
  - `id BIGSERIAL PRIMARY KEY`
  - `user_id BIGINT NOT NULL REFERENCES users (id)`
  - `file_name VARCHAR(255) NOT NULL`
  - `sheet_name VARCHAR(120) NULL`
  - `total_rows INTEGER NOT NULL CHECK (total_rows >= 0)`
  - `imported_count INTEGER NOT NULL CHECK (imported_count >= 0)`
  - `price_pending_count INTEGER NOT NULL CHECK (price_pending_count >= 0)`
  - `skipped_duplicate_count INTEGER NOT NULL CHECK (skipped_duplicate_count >= 0)`
  - `error_count INTEGER NOT NULL CHECK (error_count >= 0)`
  - `categories_created_count INTEGER NOT NULL DEFAULT 0 CHECK (categories_created_count >= 0)`
  - `imported_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP`
- **`import_batch_items`:**
  - `id BIGSERIAL PRIMARY KEY`
  - `batch_id BIGINT NOT NULL REFERENCES import_batches (id)`
  - `row_number INTEGER NOT NULL CHECK (row_number >= 1)`
  - `status VARCHAR(30) NOT NULL CHECK (status IN ('IMPORTED', 'SKIPPED_DUPLICATE', 'ERROR'))`
  - `raw_code VARCHAR(64) NULL`
  - `resolved_code VARCHAR(64) NULL`
  - `product_id BIGINT NULL REFERENCES products (id)`
  - `product_name VARCHAR(200) NULL`
  - `category_name VARCHAR(100) NULL`
  - `base_unit_abbreviation VARCHAR(16) NULL`
  - `initial_stock NUMERIC(14, 4) NOT NULL DEFAULT 0.0000 CHECK (initial_stock >= 0)`
  - `price_pending BOOLEAN NOT NULL DEFAULT FALSE`
  - `detail_message VARCHAR(500) NULL`
- **Índices:**
  - `idx_import_batches_imported_at` en `(imported_at DESC, id DESC)`
  - `idx_import_batch_items_batch_row` en `(batch_id, row_number ASC)`
- **Por qué estas 2 tablas ahora:** `docs/context/02-modelo-datos.md` define que `inventory_movements.reference_type + reference_id` es polimórfica y debe apuntar a una entidad real verificada. `import_batches.id` provee ese `reference_id` real para `EXCEL_IMPORT`, y `import_batch_items` conserva exactamente qué fila del Excel originó qué `product_id` (o por qué se omitió/falló).

### 2. Dependencia Apache POI y Parser Multi-Formato (`ExcelFileParser`)
- **Dependencia en `backend/pom.xml`:**
  - `org.apache.poi:poi-ooxml` (versión estable `5.3.0`) para lectura de `.xlsx` (con `FormulaEvaluator` y `DataFormatter`) y generación de la plantilla oficial `.xlsx`.
  - Para `.csv`: parser RFC-4180 ligero implementado en Java sin dependencias adicionales, soportando UTF-8 (retirando BOM `\uFEFF`), detección automática de delimitador (`;` vs `,`), campos entrecomillados `""` y saltos de línea `\r\n` / `\n`.
  - Configurar límite seguro de upload multipart en `application.yml` (`spring.servlet.multipart.max-file-size: 10MB`, `max-request-size: 10MB`).
- **Selección de hoja en `.xlsx`:**
  - Extrae la lista `availableSheets` de todas las pestañas visibles.
  - Si `sheetName` viene en la petición, busca esa hoja (error `400` si no existe).
  - Si `sheetName` no se envía: prioriza en orden (1) hoja llamada `ventas`, `plantilla`, `productos`, `catalogo` o `catálogo` (case-insensitive), (2) primera hoja que contenga una fila de encabezados con columna `Productos`/`nombre` reconocible, (3) primera hoja del libro.
- **Detección de fila de encabezados (primeras 10 filas):**
  - Normaliza cada celda de texto (`trim`, minúsculas, sin tildes, espacios múltiples colapsados, guiones/guiones bajos normalizados).
  - Identifica la primera fila que contenga al menos una columna mapeable a `nombre` (y preferiblemente otra columna reconocida), permitiendo tolerar banners/títulos en las filas superiores del Excel real.
- **Plantilla oficial reducida (`ExcelTemplateGenerator`):**
  - Se alinea al formato real del cliente: genera un `.xlsx` con pestaña `ventas` (y `.csv` equivalente) con las **5 columnas esenciales** (`codigo`, `Productos`, `compra`, `oferta $`, `venta bcv`).
  - Las columnas opcionales extendidas (`categoria`, `unidad_base`, `margen_pct`, `stock_inicial`, `stock_minimo`) siguen siendo aceptadas por el parser si se incluyen, pero no se exigen en la plantilla oficial reducida.
  - Las columnas de cálculo/operación del Excel real (`utilidad`, `bcv dia`, `bcv $`, `total bs`, `venta en $`, `total $ bcv`) se ignoran silenciosamente al importar el catálogo.
- **Tabla de alias de columnas (Plantilla oficial reducida + Excel real `ventas 2026 copia.xlsx`):**
  - `codigo` ← `codigo`, `cod`, `sku`, `ref`, `referencia`, `codigo producto`, `cod producto`
  - `nombre` ← `productos`, `nombre`, `producto`, `descripcion`, `articulo`, `item`, `nombre producto`
  - `categoria` *(opcional)* ← `categoria`, `rubro`, `linea`, `departamento`, `grupo`, `familia`
  - `unidad_base` *(opcional)* ← `unidad_base`, `unidad base`, `unidad`, `und`, `medida`, `u m`, `um`
  - `costo_usd` ← `compra`, `costo_usd`, `costo usd`, `costo`, `costo compra`, `costo base`, `costo base usd`, `precio compra`
  - `margen_pct` *(opcional)* ← `margen_pct`, `margen pct`, `margen`, `margen %`, `porcentaje margen`, `% margen` *(deliberadamente NO mapea `utilidad` porque en el Excel del cliente `utilidad` es monto USD `= compra * %`, no porcentaje)*
  - `precio_venta_usd` ← `venta bcv`, `venta_bcv`, `precio_venta_usd`, `precio venta usd`, `precio venta`, `venta usd`, `precio usd`, `precio`
  - `oferta_usd` ← `oferta $`, `oferta_$`, `oferta_usd`, `oferta usd`, `oferta`, `precio oferta`, `precio oferta usd`, `divisas`
  - `stock_inicial` *(opcional)* ← `stock_inicial`, `stock inicial`, `stock`, `existencia`, `existencias`, `cantidad`, `inventario`
  - `stock_minimo` *(opcional)* ← `stock_minimo`, `stock minimo`, `min_stock`, `min stock`, `minimo`, `stock min`
- **Limpieza exacta con `BigDecimal` (sin `float`/`double`):**
  - **Códigos numéricos de Excel:** usar `DataFormatter` (en locale `en-US`) sobre celdas `NUMERIC` sin fórmula para evitar `"10016.0"`; si aún termina en `.0` sin decimales significativos, recortar con `BigDecimal.stripTrailingZeros().toPlainString()`.
  - **Celdas numéricas / fórmulas:** si es `FORMULA`, evaluar vía `FormulaEvaluator` (o leer valor numérico cacheado si la fórmula referencia otra hoja no evaluable; si resulta `ERROR` de Excel como `#REF!`/`#DIV/0!`, reportar error de celda legible). Convertir `CellType.NUMERIC` usando `BigDecimal.valueOf(cell.getNumericCellValue())` solo como puente desde la API de POI (o `NumberToTextConverter.toText(...)` de Apache POI, que evita artefactos IEEE-754 como `1.2300000000000002` — preferimos `new BigDecimal(NumberToTextConverter.toText(cell.getNumericCellValue()))`!).
  - **Cadenas numéricas:** retirar `$`, `USD`, `Bs`, `%`, espacios; soportar formato latino `"1.250,50"` (si contiene `,` y `.`, el último separador es decimal; si solo tiene `,` con 1–6 dígitos decimales, convertir `,` → `.`).

### 3. Reglas de Validación, Deduplicación y Asociación con el Esquema (`ExcelImportService`)
- **Normalización de texto:**
  - `normalizeCode(raw)`: `trim().toUpperCase(Locale.ROOT)`. Vacío → `null` (se autogenera `INT-XXXX` al confirmar).
  - `normalizeNameKey(raw)`: `trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT)` (para detección de duplicados sin código).
  - `cleanDisplayName(raw)`: `trim().replaceAll("\\s+", " ")`.
- **Deduplicación (solo altas nuevas, cero sobrescritura):**
  - Se precargan en memoria antes de iterar las filas:
    - `Set<String> existingCodes` desde `products` (en mayúsculas).
    - `Set<String> existingNormalizedNames` desde `products` (nombres normalizados).
    - `Set<String> seenCodesInFile` y `Set<String> seenNoCodeNamesInFile` para evitar colisiones intra-archivo.
  - **Regla 1 (con código):** si `code` está en `existingCodes` → `SKIPPED_DUPLICATE` (`"Código ya existe en el catálogo"`). Si está en `seenCodesInFile` → `SKIPPED_DUPLICATE` (`"Código repetido dentro del mismo archivo"`).
  - **Regla 2 (sin código):** si `normalizeNameKey(name)` está en `existingNormalizedNames` → `SKIPPED_DUPLICATE` (`"Producto sin código omitido: ya existe un producto con el mismo nombre exacto"`). Si está en `seenNoCodeNamesInFile` → `SKIPPED_DUPLICATE` (`"Producto sin código repetido dentro del mismo archivo"`).
- **Asociación con `categories`:**
  - Precargar `Map<String, Category> categoriesByLowerName` (`trim + collapse spaces + lower`).
  - Vacío → `"General"` (siempre existe por seed `V2`).
  - Si no existe en BD → registrar en `newCategoriesToCreate` (LinkedHashSet preservando capitalización limpia de la primera aparición); durante `confirm`, crear cada categoría nueva en `categories` antes de insertar productos.
- **Asociación con `units`:**
  - Precargar todas las unidades de `units` indexadas por nombre normalizado (sin tildes), abreviatura normalizada y tabla corta de alias comunes (`unid`/`u`/`pza`/`pieza` → `UND`, `mt`/`mts`/`metros` → `m`, `kilo`/`kilos`/`kgs` → `kg`, `cajas` → `CAJ`, `paquetes`/`pqt` → `PAQ`, `rollos` → `ROL`, `galon`/`galones` → `GAL`).
  - Vacío → `"Unidad"` (`UND`).
  - Si el valor provisto no coincide con ninguna unidad en `units` → `ERROR` (`"Unidad base no reconocida: '<valor>'. Usa una unidad existente o créala en Catálogo > Unidades"`). Así se garantiza que `allows_fraction` nunca sea adivinado incorrectamente.
- **Precios, márgenes, ofertas y stock mínimo:**
  - `costo_usd`: default `0.000000` (6 dec). Si `< 0` → `ERROR`.
  - `margen_pct`: default `40.0000` (4 dec). Si `< 0` → `ERROR`.
  - `precio_venta_usd`: opcional; si `< 0` → `ERROR`. Si vacío y `costo_usd > 0`, `ProductPricingCalculator` calcula `costo * (1 + margen/100)`. Si vacío o `0` y `costo_usd == 0`, queda `0.0000` y `pricePending = true` (`READY_PRICE_PENDING`).
  - `oferta_usd`: opcional; si `<= 0` → `ERROR`; si `salePrice == 0` o `oferta_usd >= salePrice` → **no bloquea ni marca `ERROR` la fila**: omite `offerPriceUsd` (`null`), importa el producto normalmente (`READY` / `IMPORTED`) y agrega un mensaje de aviso explicando el motivo (ej. `"Oferta USD ($X) omitida: debe ser menor al precio de venta BCV ($Y)"` o `"Oferta USD omitida porque el precio regular está pendiente"`).
  - `stock_minimo`: si vacío → **`5.0000`** (confirmado por el usuario); si `< 0` → `ERROR`.
  - `stock_inicial`: si vacío → `0.0000`; si `< 0` → `ERROR`; si `> 0` y `!baseUnit.isAllowsFraction()` y `stockInicial.stripTrailingZeros().scale() > 0` → `ERROR` (`"La unidad '<unidad>' no admite stock inicial fraccionado"`).
- **Confirmación transaccional (`@Transactional`):**
  - Re-ejecuta el análisis sobre el archivo subido (`MultipartFile` + `sheetName` opcional) dentro de la transacción para garantizar cero drift entre preview y confirm.
  - Si no hay ninguna fila `READY` / `READY_PRICE_PENDING`, lanza `BusinessException` (`400 Bad Request`).
  - Inserta primero el `ImportBatch` (con contadores finales) para obtener `batch.getId()`.
  - Crea categorías nuevas pendientes.
  - Para cada fila válida:
    - Resuelve código (manual o `INT-XXXX` vía `product_internal_code_seq`, reutilizando el mismo generador seguro).
    - Guarda `Product` en `products`.
    - Inicializa stock en `0.0000` vía `inventoryService.initializeZeroStock(product)`.
    - Si `initialStock > 0`, llama a `inventoryService.applyMovement(product, user, MovementType.ENTRY, MovementReferenceType.EXCEL_IMPORT, batch.getId(), initialStock, "Stock inicial por importación Excel (" + fileName + ")")`.
    - Registra `ImportBatchItem` con `status = IMPORTED`, `productId = product.getId()`, `resolvedCode = product.getCode()`.
  - Para filas `SKIPPED_DUPLICATE` y `ERROR`, registra su `ImportBatchItem` correspondiente para auditoría completa del archivo.
  - Registra un evento consolidado en `audit_logs` (`entityType = "IMPORT_BATCH"`, `entityId = batch.getId()`, `action = "EXCEL_IMPORT_CONFIRM"`, resumen de contadores y nombre de archivo).

### 4. Contratos REST y Seguridad (`SecurityConfig`)
- Regla en `SecurityConfig`: `.requestMatchers("/api/imports/**").hasRole("ADMIN")` + `@PreAuthorize("hasRole('ADMIN')")` en `ExcelImportController`.
- Endpoints:
  - `GET /api/imports/template?format=xlsx|csv` (`200 OK`): descarga con `Content-Disposition: attachment; filename="plantilla_productos_ferreteria_vm.xlsx"` (o `.csv`).
  - `POST /api/imports/preview` (`multipart/form-data`: `file`, `sheetName?` → `200 OK`):
    - Response (`ImportPreviewResponse`): `{ fileName, selectedSheet, availableSheets, headerRowNumber, detectedColumns: Record<string, string>, totalRows, readyCount, pricePendingCount, skippedDuplicateCount, errorCount, newCategories: string[], rows: ImportPreviewRowResponse[] }`
    - `ImportPreviewRowResponse`: `{ rowNumber, status: "READY" | "READY_PRICE_PENDING" | "SKIPPED_DUPLICATE" | "ERROR", rawCode, resolvedCodePreview, autoGeneratedCode, name, categoryName, newCategory, baseUnitName, baseUnitAbbreviation, costBaseUsd, markupPct, salePriceUsd, offerPriceUsd, initialStock, minimumStock, pricePending, messages: string[] }`
  - `POST /api/imports/confirm` (`multipart/form-data`: `file`, `sheetName?` → `201 Created`):
    - Response (`ImportBatchDetailResponse`): `{ id, fileName, sheetName, importedByUserId, importedByFullName, importedAt, totalRows, importedCount, pricePendingCount, skippedDuplicateCount, errorCount, categoriesCreatedCount, createdCategories: string[], items: ImportBatchItemResponse[] }`
  - `GET /api/imports/batches` (`200 OK`): lista de `ImportBatchSummaryResponse` ordenada por `importedAt DESC, id DESC`.
  - `GET /api/imports/batches/{id}` (`200 OK`): `ImportBatchDetailResponse` con todas sus filas `items`.

### 5. Diseño Frontend (`frontend/src/routes/importar.tsx` y `frontend/src/services/api.ts`)
- **`frontend/src/services/api.ts`:**
  - Añadir helper `apiMultipartRequest<T>(path, formData)` (sin fijar `Content-Type` manual para que el navegador genere el `boundary`, conservando `Authorization: Bearer ...` y el manejo uniforme de `401`/`ApiError`) y helper `downloadImportTemplate(format: "xlsx" | "csv")` que descarga el blob autenticado con JWT y dispara la descarga en navegador.
  - Exportar tipos y funciones `previewExcelImport`, `confirmExcelImport`, `fetchImportBatches`, `fetchImportBatchDetail`.
- **`frontend/src/routes/importar.tsx`:**
  - Mantiene `<AdminOnly>`. Elimina por completo `useStore()`, `sample`, `parseCsv` y la importación dinámica de `xlsx` en cliente (el parsing autoritativo vive en backend con `BigDecimal` y POI).
  - **Paso 1 — Subir archivo y plantillas:**
    - Botones `"Descargar plantilla .xlsx"` y `"Descargar plantilla .csv"`.
    - Zona drag & drop / file picker `.xlsx` y `.csv`, mostrando ayuda clara de columnas soportadas (plantilla oficial + Excel actual `ventas`).
  - **Paso 2 — Vista previa y validación:**
    - Selector de hoja (`<select>`) visible cuando `preview.availableSheets.length > 1`, que re-invoca `previewExcelImport(file, newSheet)` automáticamente.
    - Barra de badges semánticos V&M: verdes (`Listos`), ámbar (`Precio pendiente`), neutrales (`Duplicados omitidos`), rojos (`Errores`) y aviso de `Categorías nuevas` que se crearán al confirmar.
    - Botones de filtro por estado (`Todos`, `Listos`, `Precio pendiente`, `Duplicados`, `Errores`) + tabla detallada.
    - Botón `"Confirmar importación (N productos)"` deshabilitado si `readyCount + pricePendingCount === 0` o mientras muta.
  - **Paso 3 — Confirmación y trazabilidad:**
    - Resumen del lote `#id` con contadores reales, botón `"Ver en catálogo"` (`/catalogo`), `"Ver kardex"` (`/inventario`) y `"Nueva importación"`.
  - **Sección inferior — Historial de importaciones recientes:**
    - `useQuery(["import-batches"], fetchImportBatches)` con tabla de lotes históricos y diálogo/drawer para inspeccionar el detalle por fila (`fetchImportBatchDetail`).

## Riesgos / Trade-offs
- **[Riesgo] Descarga de `org.apache.poi:poi-ooxml` en entorno Maven:** requiere resolución de dependencias desde Maven Central la primera vez → **Mitigación:** fijar versión `5.3.0` estándar de Apache POI compatible con Java 21 y Spring Boot 3.4, y verificar `mvn test` completo.
- **[Riesgo] Fórmulas del Excel real con celdas vacías o referencias externas (`#REF!`, `#VALUE!`):** → **Mitigación:** envolver la evaluación de cada celda numérica en manejo defensivo usando `NumberToTextConverter.toText(...)` y capturar errores de fórmula por celda para marcar solo esa fila como `ERROR` sin abortar el resto del libro.
- **[Riesgo] Re-subida accidental del mismo Excel sin códigos (las ~437 filas sin código):** → **Mitigación:** deduplicación automática por nombre exacto normalizado cuando `codigo` está vacío, tanto contra `products` existentes como intra-archivo.
- **[Riesgo] Pérdida de trazabilidad si falla una fila a mitad de la inserción:** → **Mitigación:** toda la confirmación corre en `@Transactional`; solo las filas previamente validadas se insertan y cualquier excepción inesperada revierte atómicamente productos, categorías, `product_stock`, `inventory_movements` e `import_batches`.

## Plan de Migración
1. Al iniciar Spring Boot, Flyway aplica automáticamente `V4__init_excel_import.sql` creando `import_batches` e `import_batch_items` sin alterar tablas previas (`V1`–`V3`).
2. Para rollback durante desarrollo basta eliminar `import_batch_items`, `import_batches` y la fila versión `4` de `flyway_schema_history`.
