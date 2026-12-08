# Backlog del MVP — Sistema de Ferretería (Entrega Enero)

## 1. Mapa de Vertical Slices (Orden Estricto de Ejecución)

| Orden | ID de Cambio (`change-id`) | Módulo / Slice | Depende de | Estado |
| :---: | :--- | :--- | :--- | :---: |
| **1** | `01-base-auth-tasas` | Estructura Spring Boot + Flyway, Login JWT (`ADMIN`/`OPERATOR`), `audit_logs` y Tasa USD/VES (BCV + manual). | Ninguno | Completado |
| **2** | `02-catalogo-buscador` | Categorías, unidades, `products` (código manual/auto, costo 6 dec, margen 40%, `offer_price_usd`), `product_units` y buscador rápido de mostrador. | `01` | Completado |
| **3** | `03-inventario-movimientos` | `product_stock`, entradas/salidas/ajustes manuales (solo Admin), bloqueo de stock negativo, kardex y alertas de stock bajo. | `02` | Completado |
| **4** | `04-importacion-excel` | Plantilla `.xlsx`/`.csv`, previsualización con validación, omisión de duplicados, "Precio pendiente" y stock inicial auditable. | `03` | Completado |
| **5** | `05-pos-contado-caja` | Carrito POS, cobro de contado en USD, VES o **pagos mixtos** (`sale_payments`), sugerencia `offer_price_usd` (100% USD), negociación exclusiva Admin, comprobante imprimible, anulación y Resumen Diario de Caja. | `03` | Pendiente |negociación exclusiva Admin, comprobante imprimible, anulación y Resumen Diario de Caja. | `03` | Pendiente |
| **6** | `06-clientes-cxc` | CRUD Clientes, ventas a crédito en moneda única (`accounts_receivable`), abonos parciales/totales (`customer_payments`) y vista `x cobrar`. | `05` | Pendiente |
| **7** | `07-compras-cxp` | CRUD Proveedores, compras contado/crédito (`DRAFT` → `CONFIRMED` → `CANCELLED`), entrada automática a inventario, `accounts_payable`, abonos y alertas de vencimiento. | `03` | Pendiente |

## 2. Criterios de Cierre por Slice (Definition of Done)
Para marcar un slice como `Completado`:
1. Migración Flyway aplicada limpiamente en PostgreSQL local.
2. Endpoints REST probados con tests unitarios/integración (incluyendo casos de error: stock negativo, permisos de `OPERATOR`, moneda mezclada).
3. Pantalla correspondiente en `frontend/` conectada a la API real (sin *mock data*) y compilando sin errores.