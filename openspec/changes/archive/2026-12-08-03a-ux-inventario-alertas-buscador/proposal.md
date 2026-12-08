# Propuesta: 03a-ux-inventario-alertas-buscador (Mejoras de UX en Inventario: Alertas Colapsables con Filtros/Scroll y Buscador de Productos)

## Por qué
Tras habilitar la importación masiva desde el Excel real del cliente (~563 productos que inicialmente ingresan con `stock = 0`), la pantalla `/inventario` presenta dos cuellos de botella de usabilidad:
1. **Saturación visual en el panel de alertas:** El bloque superior *"Alertas de stock bajo y agotados"* renderiza cientos de etiquetas expandidas al cargar la vista, ocupando prácticamente el 100% de la pantalla, empujando el formulario de movimientos y el Kardex hacia abajo, y mezclando productos que realmente se están agotando (`0 < stock <= mínimo`) con cientos de productos recién importados aún sin conteo inicial (`stock = 0`).
2. **Fricción al elegir producto en un catálogo grande:** El formulario *"Registrar movimiento manual"* utiliza un `<select>` nativo con cientos de opciones (`<option>`), volviendo lento e incómodo localizar un producto por código o nombre frente a una caja de búsqueda rápida como la de `/catalogo`.

## Qué cambia
1. **Panel compacto y desplegable de Alertas de stock bajo y agotados (`frontend/src/routes/inventario.tsx`):**
   - **Colapsado por defecto:** Al entrar a `/inventario`, se muestra una barra compacta de una sola línea con el título, los contadores semánticos (`N agotados` en rojo peligro y `M stock bajo` en ámbar advertencia) y un botón desplegable (`Ver alertas` / `Ocultar alertas`), manteniendo el formulario de movimientos y el Kardex visibles de inmediato en el primer pantallazo.
   - **Vista desplegada controlada (sin empujar la página):** Al expandir el panel (usando `Collapsible` de `@/components/ui/collapsible`), incluye:
     - **Filtros rápidos por severidad:** `Todos (T)`, `Stock bajo (> 0)` (ideal para priorizar reposición real separándola de productos recién importados en cero) y `Agotados (0)` (además, hacer clic directamente en los badges del encabezado puede abrir el panel pre-filtrado en esa categoría).
     - **Mini-buscador interno:** Caja de texto para filtrar alertas al instante por código, nombre o categoría.
     - **Contenedor con altura máxima fija y scroll interno** (`max-h-60 overflow-y-auto`), garantizando que jamás desplace el área de trabajo aunque existan más de 500 productos en alerta.
     - Al hacer clic en un ítem de alerta, preselecciona el producto en el formulario de movimiento manual y enfoca el campo de cantidad para agilizar la carga de stock.
2. **Buscador interactivo de productos en el formulario de movimiento manual (`frontend/src/routes/inventario.tsx`):**
   - Reemplazar el `<select>` nativo de productos por una **caja de texto y búsqueda instantánea** (estilo `/catalogo`, con icono `Search`, búsqueda por código o nombre sin distinción de mayúsculas/acentos y soporte de teclado `Enter` para seleccionar la primera coincidencia o código exacto).
   - Mostrar una lista desplegable acotada con scroll de coincidencias (código en monoespaciado, nombre, categoría y `StockBadge` actual).
   - Una vez seleccionado el producto (ya sea desde el buscador o haciendo clic en una alerta), mostrar una **tarjeta compacta de producto seleccionado** con su código, nombre, existencia actual (`StockBadge`) y botón `"Cambiar"` / limpiar (`×`) para buscar otro producto rápidamente.
3. **Pruebas automatizadas de UI (`frontend/src/test/inventory.test.tsx`):**
   - Actualizar y ampliar los tests de `/inventario` verificando el estado colapsado inicial de las alertas, la expansión/filtrado (`Stock bajo` vs `Agotados` + búsqueda interna), la selección desde una alerta hacia el formulario y la búsqueda/selección de producto por caja de texto.

## Capacidades (Specs)

### New Capabilities
- *(Ninguna)*

### Modified Capabilities
- `ui-inventory-kardex`: Actualización de los requisitos del panel de alertas (colapsado por defecto, desplegable con filtros `Stock bajo` / `Agotados`, buscador interno y altura máxima con scroll) y del selector de producto en el formulario de movimientos manuales (caja de búsqueda por código/nombre en lugar de `<select>` nativo).

## Fuera de Alcance
- Cambios en base de datos (Flyway) o en endpoints del backend Spring Boot (`GET /api/inventory/low-stock` y `GET /api/products` ya proveen todos los campos requeridos).
- Modificaciones en `/catalogo`, `/importar` o futuros slices de POS (`05-pos-contado-caja`).

## Impacto
- **Base de datos y Backend:** Sin cambios (`0` migraciones, `0` endpoints modificados).
- **Frontend:** Refactorización focalizada de UI/UX en `frontend/src/routes/inventario.tsx` (reutilizando `@/components/ui/collapsible` e `Input` existentes, sin nuevas dependencias npm) y actualización de `frontend/src/test/inventory.test.tsx`.
