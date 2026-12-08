# Diseño Técnico: 03a-ux-inventario-alertas-buscador

## Contexto
- En `frontend/src/routes/inventario.tsx`, el panel *"Alertas de stock bajo y agotados"* renderiza todos los elementos de `GET /api/inventory/low-stock` en un `flex-wrap` siempre expandido. Tras importar el catálogo real desde Excel (~563 productos con `stock_inicial = 0` y `minimum_stock = 5`), todos aparecen agotados (`0 / mín 5`), ocupando la totalidad del viewport.
- Adicionalmente, el campo `"Producto"` del formulario *"Registrar movimiento manual"* usa un `<select>` HTML con todos los productos activos, obligando a hacer scroll manual en lugar de buscar por código o nombre como en `/catalogo`.
- No se requiere ningún cambio en base de datos ni en el backend Spring Boot: tanto `GET /api/inventory/low-stock` como `GET /api/products` ya entregan la estructura completa y liviana (~560 registros ≈ 40–70 KB en JSON local).

## Objetivos / No-Objetivos

**Objetivos (Goals):**
- Mantener el formulario de movimientos manuales y la tabla de Kardex visibles en el primer pantallazo (*above the fold*) independientemente de si existen 5 o 600 alertas de stock.
- Permitir separar con un clic los productos con **stock bajo real (`0 < currentStock <= minimumStock`)** de los **agotados (`currentStock === 0`, incluidos los recién importados)**, con búsqueda instantánea y altura máxima fija (`max-h-60 overflow-y-auto`).
- Sustituir el `<select>` de productos del formulario por una caja de búsqueda rápida por código/nombre (con coincidencias priorizadas, soporte de tecla `Enter` y tarjeta de producto seleccionado con opción de cambio rápido).

**No-Objetivos (Non-Goals):**
- Cambios en esquemas SQL, endpoints REST o paginación compleja en servidor (para un catálogo local de ~500–2.000 productos en LAN/localhost, el filtrado en memoria con `useMemo` responde en `< 1 ms`).

## Decisiones Técnicas

### 1. Panel Colapsable de Alertas con Filtros y Scroll Acotado (`Collapsible`)
- **Componente base:** Reutilizar `Collapsible`, `CollapsibleTrigger` y `CollapsibleContent` de `@/components/ui/collapsible` dentro de la tarjeta superior de alertas.
- **Estado local:**
  - `alertsOpen: boolean` inicializado en `false` (colapsado por defecto).
  - `alertSeverityFilter: "ALL" | "LOW_ONLY" | "OUT_OF_STOCK"` inicializado en `"ALL"`.
  - `alertSearch: string` inicializado en `""`.
- **Barra compacta (siempre visible, 1 línea en desktop):**
  - Icono `AlertTriangle` + título `"Alertas de stock bajo y agotados"`.
  - Badges interactivos de resumen siguiendo la paleta semántica de `docs/context/04-guia-ui-lovable.md`:
    - Badge rojo peligro (`N agotados`): al hacer clic abre el desplegable pre-filtrado en `"OUT_OF_STOCK"` (si ya estaba abierto en ese filtro, permite alternar).
    - Badge ámbar advertencia (`M stock bajo`): al hacer clic abre el desplegable pre-filtrado en `"LOW_ONLY"`.
  - Botón `CollapsibleTrigger` (`Ver alertas` + icono `ChevronDown` / `Ocultar alertas` + `ChevronUp`), deshabilitado o discreto si `lowStockAlerts.length === 0` (mostrando en línea `"Sin alertas activas"`).
- **Contenido desplegado (`CollapsibleContent`):**
  - Barra de herramientas compacta:
    - Botones de filtro rápido: `Todos (${total})`, `Stock bajo (${lowOnlyCount})` y `Agotados (${outOfStockCount})`.
    - `<Input>` compacto (`h-8`, icono `Search`, `aria-label="Buscar en alertas de stock"`) para filtrar por `productCode`, `productName` o `categoryName` (normalizando minúsculas y acentos).
  - Contenedor de resultados:
    - `max-h-60 overflow-y-auto pr-1` con grilla compacta (`grid gap-1.5 sm:grid-cols-2 lg:grid-cols-3`) de botones de alerta.
    - Si hay más de 100 coincidencias en la vista filtrada actual, renderizar las primeras `100` con un botón ligero `"Mostrar más (+X)"` para mantener el DOM instantáneo incluso en equipos modestos de mostrador.
    - Al hacer clic en una alerta: selecciona el producto en el formulario (`selectProduct(alert.productId)`), limpia la búsqueda del formulario y enfoca el input numérico de `Cantidad` (`qtyInputRef.current?.focus()`).

### 2. Buscador de Producto Estilo Catálogo en el Formulario de Movimiento Manual
- **Reemplazo del `<select>` nativo:**
  - Estado local:
    - `selectedProductId: number | null`
    - `productSearch: string`
    - `searchDropdownOpen: boolean`
  - **Modo A — Sin producto seleccionado (`selectedProduct === null`):**
    - Renderiza un `<Input>` con icono `Search` (`aria-label="Buscar producto"`, `placeholder="Buscar por código o nombre…"`).
    - Al enfocar o escribir en el input (`searchDropdownOpen === true`), muestra debajo una lista de resultados (`role="listbox"`, `max-h-56 overflow-y-auto rounded-md border bg-popover shadow-md`) con hasta `12` coincidencias ordenadas por relevancia:
      1. Coincidencia exacta de código (`code === query`)
      2. Prefijo de código (`code.startsWith(query)`)
      3. Inclusión en código o nombre (ignorando mayúsculas y tildes)
    - Cada opción (`role="option"`, botón accesible) muestra: `code` en `font-mono`, `name`, `categoryName` y `<StockBadge />` actual.
    - Presionar `Enter` en la caja de búsqueda cuando hay al menos 1 resultado selecciona automáticamente la primera coincidencia (ideal para lector de código o escritura rápida de código) y pasa el foco al input de `Cantidad`.
  - **Modo B — Con producto seleccionado (`selectedProduct !== null`):**
    - Renderiza una tarjeta compacta resaltada (`rounded-md border bg-secondary/60 px-3 py-2.5`) mostrando:
      - Código (`font-mono text-xs font-semibold`) + Nombre (`font-medium`) + Categoría.
      - Existencia actual con `<StockBadge />` y stock mínimo (`mín X UND`).
      - Botón `"Cambiar"` (`aria-label="Cambiar producto"`, icono `X`) que limpia `selectedProductId` y devuelve el foco a la caja de búsqueda para elegir otro producto.
  - Al registrar exitosamente un movimiento (`onSuccess`), se conserva o limpia según flujo: conservar el producto seleccionado (actualizado vía TanStack Query) o mantenerlo visible permite verificar de inmediato su nuevo `StockBadge`, mientras que el botón `"Cambiar"` permite pasar al siguiente producto en un clic.

### 3. Estrategia de Pruebas (`frontend/src/test/inventory.test.tsx`)
- Actualizar los helpers de selección de producto en `inventory.test.tsx` (que antes hacían `fireEvent.change(screen.getByLabelText("Producto"), ...)`) para usar la nueva caja `"Buscar producto"` y hacer clic en la opción coincidente (`INV-01`).
- Añadir pruebas específicas para:
  1. **Alertas colapsadas por defecto:** verificar que al cargar `/inventario` se ven los badges `1 agotado` y `1 stock bajo`, pero los botones individuales de alerta no ocupan la vista hasta pulsar `"Ver alertas"` (o uno de los badges).
  2. **Filtrado interno y selección desde alerta:** desplegar alertas, filtrar por `"Stock bajo"` / `"Agotados"` o texto, hacer clic en `INV-02` y comprobar que queda cargado en la tarjeta de producto seleccionado del formulario.
  3. **Búsqueda y cambio de producto en formulario:** escribir código/nombre en `"Buscar producto"`, seleccionar de la lista de sugerencias, verificar validación `allowsFraction` / stock negativo, registrar entrada manual y pulsar `"Cambiar"` para volver al buscador.

## Riesgos / Trade-offs
- **[Riesgo] Cierre accidental de la lista de resultados al hacer clic en una opción (`onBlur` antes de `onClick`):** → **Mitigación:** Usar `onMouseDown={(e) => e.preventDefault()}` en los botones de opción de la lista de resultados (patrón estándar en React) para que el `onClick` seleccione el producto limpiamente antes de perder el foco.
- **[Riesgo] Rendimiento al renderizar >500 badges dentro del desplegable abierto:** → **Mitigación:** Acotar el render inicial a 100 ítems visibles con botón `"Mostrar más"` + scroll `max-h-60`, manteniendo el DOM ligero.
