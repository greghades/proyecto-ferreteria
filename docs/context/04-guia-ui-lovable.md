# 04 — Identidad Visual (Ferretería V&M) y Migración de Lovable (`frontend/`)

## 1. Identidad de Marca Oficial
- **Nombre comercial:** Ferretería V&M
- **Eslogan:** Construimos tus sueños
- **Logo oficial:** `frontend/public/logo-vm.png` (mostrar en pantalla de Login, cabecera del Sidebar y encabezado del comprobante imprimible).
- **Título del navegador (`index.html`):** `Ferretería V&M — Gestión y POS` (con favicon del logo).

## 2. Paleta de Colores y Tokens (Tailwind CSS)
Migrar los tokens de color del prototipo de Lovable (antes azul navy) a la identidad de **Ferretería V&M** bajo la regla **60-30-10** para máxima legibilidad en mostrador:

| Rol en UI | Color / Hex de referencia | Clase Tailwind sugerida | Uso obligatorio |
| :--- | :--- | :--- | :--- |
| **Primario (Marca)** | Naranja V&M (`#F26B00` / `#EA580C`) | `orange-600` (hover `orange-700`) | Botón principal (Cobrar, Guardar, Nuevo), ítem activo del sidebar, foco de inputs. |
| **Secundario (Acento)** | Naranja cálido (`#F97316`) | `orange-500` | Badges destacados, indicadores de progreso, detalles de marca. |
| **Estructura Oscura** | Gris Carbón (`#27272A` / `#3F3F46`) | `zinc-800` / `zinc-900` | Barra lateral (Sidebar), encabezados fuertes y tipografía principal. |
| **Fondos de Trabajo (60%)** | Blanco hueso / Neutro (`#F4F4F5`) | `zinc-50` / `zinc-100` | Fondo general de pantalla; tarjetas y tablas en blanco puro (`#FFFFFF`). |
| **Bordes y Divisores** | Gris pizarra suave (`#E4E4E7`) | `zinc-200` | Bordes de tablas, tarjetas e inputs. |
| **Semántico: Éxito** | Verde (`#16A34A`) | `emerald-600` | Venta confirmada, CxC/CxP pagada, stock saludable. |
| **Semántico: Advertencia** | Ámbar (`#D97706` / `#FEF3C7`) | `amber-500` / `amber-100` | **Stock bajo**, **Precio pendiente**, vencimientos próximos *(evitar confundir con el naranja primario)*. |
| **Semántico: Peligro** | Rojo (`#DC2626`) | `red-600` | Stock en 0, bloqueos de stock negativo, anulaciones, facturas vencidas. |

## 3. Reglas sobre el Prototipo Clonado de Lovable
- **Conservar:** Estructura de layout, componentes shadcn/Tailwind, espaciados y fluidez de tablas/modales aprobados por el cliente.
- **No hacer:** No usar fondos naranjas ni negro puro (`#000000`) en pantallas de trabajo densas (tablas de inventario o POS).
- **Comprobante imprimible (`@media print`):** Encabezado con logo `Ferretería V&M` (en escala de grises para impresión limpia), eslogan *"Construimos tus sueños"*, número de comprobante, fecha, tasa aplicada, detalle de ítems y desglose de métodos de pago.

## 4. Transición de Mock Data a API Real (Spring Boot)
- Eliminar progresivamente los arreglos locales (*mock data*) conforme se completa cada *Vertical Slice*.
- Centralizar las llamadas HTTP en `frontend/src/services/api.ts` (con interceptor JWT).
- **Selector de Rol de Lovable:** Reemplazar el selector de prueba en la barra superior por la sesión real autenticada (`ADMIN` vs. `OPERATOR`). El `OPERATOR` nunca debe ver en el DOM columnas de costo de compra, márgenes ni botones de ajuste, anulación o compras.

## 5. Ajustes Funcionales sobre el Prototipo Clonado
1. **POS (Punto de Venta):**
   - **Conservar pagos mixtos para Contado (`CASH`):** Mantener el flujo de pago mixto del prototipo (dividir cobro entre varios métodos/monedas mostrando saldo restante en tiempo real).
   - **Restringir Crédito (`CREDIT` / `x cobrar`) a moneda única:** Al elegir "Crédito", obligar a seleccionar cliente y una sola moneda fija (`USD` o `VES`), bloqueando mezcla de monedas.
   - **Precio Oferta Divisas:** Sugerir `offer_price_usd` automáticamente cuando el cobro de contado sea 100% en USD. Permitir descuento manual solo si el usuario autenticado es `ADMIN`.
2. **Módulos activos en esta entrega (Enero):**
   - Dashboard / Resumen Diario de Caja (con alertas de stock bajo, precio pendiente y vencimientos CxP).
   - Catálogo y Buscador Rápido de Mostrador.
   - Control de Inventario y Kardex (sin calibración por peso).
   - Importación Masiva Excel (3 pasos: subir → previsualizar → confirmar).
   - Punto de Venta (POS) + Comprobante imprimible (`@media print`).
   - Cuentas por Cobrar (`x cobrar`) y Clientes.
   - Compras, Proveedores y Cuentas por Pagar (CxP).
3. **Ocultar / No conectar (Fuera de Alcance):**
   - Presupuestos, Gastos Operativos, Calibración por peso y Respaldos VPS deben quedar ocultos o eliminados del menú lateral.