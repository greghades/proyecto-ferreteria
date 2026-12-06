# 03 — Perfil del Excel Actual y Reglas de Importación

## 1. Diagnóstico del Archivo Real (`ventas 2026 copia.xlsx`)
El cliente opera actualmente con un archivo de 10 pestañas sin estructura normalizada. Las 3 pestañas relevantes para el negocio y la migración inicial son:

1. **`ventas` (Catálogo real — 563 productos):**
   - **Códigos:** Solo 126 filas tienen código (`ALGX800`, `10016`, `FR0937`); **437 filas están vacías**.
   - **Sin stock ni categoría:** El archivo no lleva existencias ni categorías.
   - **Fórmulas actuales:**
     - `compra`: Costo base en USD.
     - `utilidad`: `= compra * 40%` (margen predeterminado del 40%).
     - `venta bcv`: `= compra + utilidad` (Precio de venta en USD a tasa BCV).
     - `bcv $`: `= venta bcv * bcv dia` (Precio en bolívares).
     - `oferta $`: Precio fijo especial en divisas (USD), independiente del precio BCV.
2. **`x cobrar` (Cuentas por Cobrar):**
   - Bloques manuales por cliente con fecha, detalle de productos, abonos parciales y saldo pendiente.
3. **`cierres` (Cuadre Diario de Caja):**
   - Métodos de pago reales que cuadran a diario: Punto Banco Activo, Punto Banco Venezuela, Transf. Bco Venezuela, Transf. Bco Activo, Transf. Bco Banesco, Zelle, Divisas en efectivo, Bolívares en efectivo y Cobranzas recibidas.

## 2. Plantilla Oficial de Importación (`.xlsx` / `.csv`)
El importador del MVP aceptará una plantilla oficial limpia (el cliente copia sus columnas desde su Excel actual) con este mapeo exacto:

| Columna Plantilla | Campo en BD (`products` / `product_stock`) | Obligatorio | Regla de Transformación / Validación |
| :--- | :--- | :---: | :--- |
| `codigo` | `products.code` | No | Si está vacío, el backend autogenera un código interno único (ej. `INT-0001`). Si ya existe en BD, **omite la fila** (no sobrescribe). |
| `nombre` | `products.name` | **Sí** | Texto limpio (`trim`). Rechazar fila si está vacío. |
| `categoria` | `products.category_id` | No | Si está vacío, asignar categoría por defecto `"General"`. Si no existe, crearla automáticamente. |
| `unidad_base` | `products.base_unit_id` | No | Si está vacío, asignar `"Unidad"` (`UND`). |
| `costo_usd` | `products.reference_unit_cost_base_usd` | No | Numérico $\ge 0$ (6 decimales). Si es `0` o vacío, marcar como **"Precio pendiente"**. |
| `margen_pct` | `products.markup_pct` | No | Numérico $\ge 0$. Si está vacío, usar `40.00` por defecto. |
| `precio_venta_usd` | `products.sale_price` | No | Si está vacío y `costo_usd > 0`, calcular `costo_usd * (1 + margen_pct/100)`. Si es `0` o vacío, bloquear venta en POS hasta configurar. |
| `oferta_usd` | `products.offer_price_usd` | No | Numérico $> 0$ opcional. Mapea la columna `oferta $` para pagos en divisas. |
| `stock_inicial` | `product_stock.quantity_base` | No | Numérico $\ge 0$ (default `0`). Si es $> 0$, crear movimiento `ENTRY` (`EXCEL_IMPORT`) en `inventory_movements`. |
| `stock_minimo` | `products.minimum_stock` | No | Numérico $\ge 0$ (default `5` `[SUPUESTO A VALIDAR]`). |

## 3. Flujo Obligatorio del Importador (Solo `ADMIN`)
1. Subir `.xlsx` / `.csv`.
2. **Previsualización:** Mostrar tabla con total de filas válidas, filas omitidas por código duplicado, filas marcadas como "Precio pendiente" y filas con error de formato.
3. **Confirmación:** Solo al confirmar se ejecuta la inserción en una transacción controlada.