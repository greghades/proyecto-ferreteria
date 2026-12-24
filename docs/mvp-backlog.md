# Backlog del MVP — Sistema de Ferretería (Entrega Enero)

## 1. Mapa de Vertical Slices (Orden Estricto de Ejecución)

| Orden | ID de Cambio (`change-id`) | Módulo / Slice | Depende de | Estado |
| :---: | :--- | :--- | :--- | :---: |
| **1** | `01-base-auth-tasas` | Estructura Spring Boot + Flyway, Login JWT (`ADMIN`/`OPERATOR`), `audit_logs` y Tasa USD/VES (BCV + manual). | Ninguno | Completado |
| **2** | `02-catalogo-buscador` | Categorías, unidades, `products` (código manual/auto, costo 6 dec, margen 40%, `offer_price_usd`), `product_units` y buscador rápido de mostrador. | `01` | Completado |
| **3** | `03-inventario-movimientos` | `product_stock`, entradas/salidas/ajustes manuales (solo Admin), bloqueo de stock negativo, kardex y alertas de stock bajo. | `02` | Completado |
| **4** | `04-importacion-excel` | Plantilla `.xlsx`/`.csv`, previsualización con validación, omisión de duplicados, "Precio pendiente" y stock inicial auditable. | `03` | Completado |
| **5** | `05-pos-contado-caja` | Carrito POS, cobro de contado en USD, VES o **pagos mixtos** (`sale_payments`), sugerencia `offer_price_usd` (100% USD), negociación exclusiva Admin, comprobante imprimible, anulación y Resumen Diario de Caja. | `03` | Completado |
| **6** | `06-clientes-cxc` | CRUD Clientes, ventas a crédito en moneda única (`accounts_receivable`), abonos parciales/totales (`customer_payments`) y vista `Cuentas por cobrar`. | `05` | Completado |
| **7** | `07-compras-cxp` | CRUD Proveedores, compras contado/crédito (`DRAFT` → `CONFIRMED` → `CANCELLED`), entrada automática a inventario, `accounts_payable`, abonos y alertas de vencimiento. | `03` | Completado |
| **8** | `08-dolarapi-bcv-sync` | Sincronización automática e idempotente de tasa BCV vía DolarApi (`https://ve.dolarapi.com/v1/dolares/oficial`), cooldown en servidor, protección de tasa `MANUAL` del día, historial diario de tasas y recálculo inmediato en lista de precios. | `01`, `02` | Completado |
| **9** | `09-unidades-decimales-estrictos` | Normalización de unidades (`Galón` entero, `Litro` fraccionable, `Cuarto`, `Cuñete`, `Saco`, `Par`) y congruencia estricta de decimales en `units`, `product_units`, `minimum_stock`, importación Excel, compras, inventario y POS. | `02`, `03`, `04`, `05`, `07` | Completado |
| **10** | `10-compra-crear-producto-rapido` | Modal de alta rápida de producto no registrado directamente desde `/compras` sin perder la compra en curso, con autogeneración de código `INT-XXXX`, validación de decimales y preselección inmediata. | `02`, `07`, `09` | Completado |
| **11** | `11-ticket-termico-58mm` | Motor de impresión térmica aislado para rollo continuo de 58 mm (ancho útil 46 mm / 48 mm, alto contraste 203 DPI para YHD-58C / YHDAA) y vista previa compacta en `SaleReceiptDialog`. | `05` | Completado |
| **12** | `12-portabilidad-instalador-windows-lan` | Empaquetado single-JAR (SPA embebido same-origin), asistente interactivo e instalador Windows sin Docker, servicio WinSW, acceso directo LAN, actualizador con rollback y guía de operación. | `01`, `11` | Completado |
| **13** | `13-pruebas-e2e-playwright-reportes` | Matriz QA (`docs/qa/`), guía MCP (`@playwright/mcp`), suite E2E multiplataforma con `@playwright/test`, scripts `run-e2e.sh`/`ps1` y generación automática de reportes HTML, JSON y Markdown. | `01`–`12` | Completado |

## 2. Fase 2 — Ecosistema de Asistente IA y Automatización (`n8n` + `pgvector` + Gemini + WhatsApp)

| Orden | ID de Cambio (`change-id`) | Módulo / Slice | Depende de | Estado |
| :---: | :--- | :--- | :--- | :---: |
| **14** | `14-n8n-pgvector-tunnel-infra` | Stack Docker separado (`n8n` + `pgvector`), inicialización BD vectorial Gemini (768 dims), exposición pública HTTPS (`ngrok` + túnel SSH) y verificación base. | `01`–`13` | Completado |
| **15** | `15-rag-conocimiento-negocio-api-agente` | Pipeline RAG del negocio en `pgvector` + endpoints seguros de solo lectura/cotización en Spring Boot para `n8n` (sin exponer costos ni violar RBAC). | `14` | Completado |
| **16** | `16-agente-whatsapp-cotizaciones-n8n` | Integración Evolution API en Docker (QR) + workflows `n8n` con Gemini (`gemini-2.5-flash` + `text-embedding-004`), RAG y cotizaciones en vivo (USD/VES/oferta divisas 100% USD). | `15` | Completado |
| **17** | `17-asistente-admin-chat-notificaciones` | Chat asistente para `ADMIN` integrado en `frontend/` + agente de notificaciones y monitor en tiempo real de conversaciones de WhatsApp con escalamiento humano. | `16` | Pendiente |

## 3. Criterios de Cierre por Slice (Definition of Done)
Para marcar un slice como `Completado`:
1. Migración Flyway aplicada limpiamente en PostgreSQL local.
2. Endpoints REST probados con tests unitarios/integración (incluyendo casos de error: stock negativo, permisos de `OPERATOR`, moneda mezclada).
3. Pantalla correspondiente en `frontend/` conectada a la API real (sin *mock data*) y compilando sin errores.