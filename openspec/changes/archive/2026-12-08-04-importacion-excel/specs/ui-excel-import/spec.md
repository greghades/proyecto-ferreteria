# Spec Delta: ui-excel-import

## Purpose

Define los requisitos de la pantalla `/importar` exclusiva para `ADMIN`, conectada a la API real de importación masiva (sin `useStore()` ni datos simulados), incluyendo descarga de plantilla oficial `.xlsx`/`.csv`, wizard de 3 pasos con selector de hoja y filtros de previsualización, confirmación auditable y consulta del historial de lotes importados.

## ADDED Requirements

### Requirement: Acceso exclusivo ADMIN y eliminación de datos simulados en /importar
El frontend SHALL restringir la ruta `/importar` exclusivamente al rol `ADMIN` mediante `<AdminOnly>`, consumir únicamente los endpoints reales `/api/imports/**` y eliminar cualquier uso de `useStore()` o botón de archivo simulado de prueba.

#### Scenario: Bloqueo de pantalla de importación para OPERATOR
- **WHEN** un usuario autenticado con rol `OPERATOR` navega a `/importar`
- **THEN** la aplicación muestra la vista de acceso restringido sin renderizar el cargador de archivos ni emitir peticiones a `/api/imports/**`

#### Scenario: Carga inicial limpia de /importar para ADMIN
- **WHEN** un usuario autenticado con rol `ADMIN` accede a `/importar`
- **THEN** la pantalla muestra el paso 1 con zona de carga `.xlsx`/`.csv`, botones de descarga de plantilla oficial reducida (`.xlsx` hoja `ventas` y `.csv` con `codigo`, `Productos`, `compra`, `oferta $`, `venta bcv`), guía visual de columnas soportadas y la sección de historial real de importaciones, sin ningún botón de "Simular carga de archivo de prueba"

### Requirement: Wizard de 3 pasos con descarga de plantilla, selector de hoja y previsualización filtrable
El frontend SHALL implementar el flujo en 3 pasos (**1. Subir archivo** → **2. Vista previa y validación** → **3. Resultado de importación**), permitiendo cambiar de pestaña si el libro `.xlsx` tiene múltiples hojas, filtrar la previsualización por estado (`Todos`, `Listos`, `Precio pendiente`, `Duplicados omitidos`, `Errores`) y confirmar solo cuando existan filas válidas.

#### Scenario: Previsualización detallada con selector de hoja y filtros por estado
- **WHEN** un `ADMIN` selecciona o arrastra un archivo `.xlsx` o `.csv` en el paso 1
- **THEN** el frontend envía `POST /api/imports/preview`, avanza al paso 2 mostrando badges de resumen (listos, precio pendiente, duplicados omitidos, errores y categorías nuevas), permite cambiar de hoja (reconsultando `/api/imports/preview` con `sheetName`) si el libro tiene varias pestañas, y renderiza la tabla fila por fila con código (o `"Autogenerar INT"`), nombre, categoría, unidad, costo, precio venta, oferta, stock inicial y detalle de validación

#### Scenario: Bloqueo de confirmación cuando no hay filas válidas
- **WHEN** la previsualización devuelve `validCount = 0`
- **THEN** el botón `"Confirmar importación"` permanece deshabilitado y la interfaz informa claramente que no hay filas válidas para importar

### Requirement: Confirmación real, refresco de caché e historial de lotes
El frontend SHALL confirmar la importación contra `POST /api/imports/confirm`, mostrar el resumen auditable del lote creado en el paso 3 (con enlaces directos a `/catalogo` e `/inventario`), invalidar las consultas de catálogo, inventario e historial, y permitir consultar lotes previos.

#### Scenario: Confirmación exitosa con actualización del historial y catálogos
- **WHEN** el `ADMIN` pulsa `"Confirmar importación"` en el paso 2 con al menos una fila válida
- **THEN** el frontend envía `POST /api/imports/confirm`, avanza al paso 3 mostrando el identificador de lote, cantidad de productos creados, productos con precio pendiente, duplicados omitidos, errores ignorados y categorías nuevas creadas, invalida `["catalog-products"]`, `["catalog-categories"]`, `["inventory-movements"]`, `["inventory-low-stock"]` y `["import-batches"]`, y muestra notificación de éxito
