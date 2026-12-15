# Matriz Maestra de Casos de Prueba E2E — Ferretería V&M

Esta matriz consolida los casos funcionales End-to-End (E2E) que validan el sistema completo (**Frontend SPA + Backend Spring Boot + PostgreSQL real**) de acuerdo con `openspec/specs/` y `docs/context/01-reglas-negocio.md`.

Sirve como **fuente única de verdad** para:
1. La suite automatizada en [`e2e/`](../../e2e/) (`@playwright/test`).
2. Las sesiones exploratorias guiadas con el **MCP de Playwright** (`docs/qa/guia-playwright-mcp.md`).

> **Regla crítica de seguridad:** Nunca ejecutes esta batería contra la base de datos de producción del cliente. Utiliza siempre una base de datos de pruebas dedicada (ej. `ferreteria_vm_e2e`).

---

## Precondiciones Generales

- Instancia del sistema corriendo en `PLAYWRIGHT_BASE_URL` (por defecto `http://localhost:8080`, ya sea el Single-JAR en Windows/Linux o `vite dev` + Spring Boot).
- `GET <BASE_URL>/api/health` responde `200 OK`.
- Base de datos PostgreSQL de pruebas (`ferreteria_vm_e2e`) inicializada por Flyway con los usuarios semilla:
  - `admin` / `Admin123*` (rol `ADMIN`)
  - `operador` / `Operador123*` (rol `OPERATOR`)
- Cada corrida automatizada utiliza un `RUN_ID` único para evitar colisiones de códigos/nombres entre ejecuciones repetidas.

---

## 1. Autenticación, RBAC y Enrutamiento SPA (`01-auth-rbac-spa.spec.ts`)

| ID | Caso de Prueba | Rol | Pasos Resumidos | Resultado Esperado |
| :--- | :--- | :---: | :--- | :--- |
| `E2E-AUTH-01` | Bloqueo de rutas privadas sin sesión | Anónimo | Navegar a `/`, `/catalogo`, `/pos` sin token JWT | Redirige automáticamente a `/login` |
| `E2E-AUTH-02` | Login fallido con credenciales inválidas | Anónimo | Ingresar usuario válido con clave errónea y enviar | Muestra alerta de error y permanece en `/login` |
| `E2E-AUTH-03` | Login exitoso como `ADMIN` y navegación completa | `ADMIN` | Iniciar sesión con `admin` | Redirige a `/` (Dashboard); sidebar muestra los 7 módulos (Dashboard, Catálogo, POS, CxC, Inventario, Importar Excel, Compras) |
| `E2E-AUTH-04` | Recarga directa en rutas SPA (same-origin) | `ADMIN` | Abrir `/catalogo`, `/pos`, `/inventario` y hacer `reload()` | La app responde `200 OK` sin 404/401 y mantiene sesión activa |
| `E2E-AUTH-05` | Login `OPERATOR` y restricción RBAC en UI | `OPERATOR` | Iniciar sesión con `operador` | Redirige a `/catalogo`; sidebar oculta Dashboard, Inventario, Importar Excel y Compras; catálogo no muestra costos ni botón "Nuevo producto" |
| `E2E-AUTH-06` | Protección API `/api/**` sin token | Anónimo | Solicitar `GET /api/products` y `GET /api/ruta-inexistente` sin header `Authorization` | Backend devuelve `401 Unauthorized` (nunca HTML del SPA) |
| `E2E-AUTH-07` | Cierre de sesión limpia token | `ADMIN` | Hacer clic en "Cerrar sesión" | Redirige a `/login` y borra el token de sesión |

---

## 2. Tasas de Cambio, Catálogo y Decimales Estrictos (`02-tasas-catalogo-decimales.spec.ts`)

| ID | Caso de Prueba | Rol | Pasos Resumidos | Resultado Esperado |
| :--- | :--- | :---: | :--- | :--- |
| `E2E-RATE-01` | Registro de tasa manual USD → VES | `ADMIN` | Abrir diálogo de tasa en header, ingresar tasa válida (ej. `65.50`) y guardar | Toast de confirmación, header actualiza tasa vigente y precios en Bs. se recalculan en catálogo |
| `E2E-RATE-02` | `OPERATOR` solo consulta historial de tasas | `OPERATOR` | Abrir diálogo de tasa en header | Ve historial de tasas pero sin campo editable ni botón para guardar tasa manual |
| `E2E-CAT-01` | Alta de producto con código manual y `offer_price_usd` | `ADMIN` | Crear producto con código único, unidad `Unidad` (entero), costo, precio regular y precio oferta USD (`< sale_price`) | Producto creado aparece en buscador de mostrador con precio USD, Bs. y badge de oferta divisas |
| `E2E-CAT-02` | Alta de producto con código autogenerado `INT-XXXX` | `ADMIN` | Crear producto dejando el campo código vacío | Sistema asigna código `INT-XXXX` automáticamente y lo muestra en la tabla |
| `E2E-CAT-03` | Validación estricta de decimales por unidad | `ADMIN` | Probar stock mínimo decimal en unidad entera (`Galón` / `Unidad`) vs. unidad fraccionable (`Litro` / `Metro`) | Rechaza decimales en unidades enteras (`allows_fraction = false`) y acepta decimales en unidades fraccionables |
| `E2E-CAT-04` | Buscador rápido de mostrador | `OPERATOR` | Buscar producto creado por nombre o código | Filtra resultados en tiempo real mostrando stock disponible y precios USD/VES sin revelar costo |

---

## 3. Inventario, Kardex e Importación Masiva Excel (`03-inventario-importacion.spec.ts`)

| ID | Caso de Prueba | Rol | Pasos Resumidos | Resultado Esperado |
| :--- | :--- | :---: | :--- | :--- |
| `E2E-INV-01` | Entrada manual de inventario y trazabilidad en Kardex | `ADMIN` | Registrar movimiento `ENTRY` de +15 unidades sobre producto de prueba | Stock incrementa en +15 y el Kardex registra el movimiento con usuario, fecha y motivo |
| `E2E-INV-02` | Bloqueo estricto de stock negativo | `ADMIN` | Intentar registrar una salida (`EXIT`) mayor al stock disponible | Backend rechaza la operación con error claro y el stock permanece sin cambios (`>= 0`) |
| `E2E-INV-03` | Alerta visual de stock bajo | `ADMIN` | Dejar stock `<= minimum_stock` en un producto | El producto aparece marcado con alerta de stock bajo en Inventario/Catálogo |
| `E2E-IMP-01` | Previsualización e importación `.xlsx` con duplicados y "Precio pendiente" | `ADMIN` | Subir archivo `.xlsx` con: (1) producto nuevo con stock inicial, (2) producto con código ya existente, (3) producto con costo/precio `0` | Previsualización marca duplicado como omitido y precio `0` como "Precio pendiente"; al confirmar crea los nuevos y genera movimiento `ENTRY` (`EXCEL_IMPORT`) |
| `E2E-IMP-02` | Bloqueo en POS de producto con "Precio pendiente" | `ADMIN` | Buscar en `/pos` el producto importado con precio `0` | No se permite añadir/vender hasta asignar precio > 0 en catálogo |

---

## 4. Punto de Venta (POS Contado, Pagos Mixtos, Ticket 58 mm y Caja) (`04-pos-contado-mixto-ticket.spec.ts`)

| ID | Caso de Prueba | Rol | Pasos Resumidos | Resultado Esperado |
| :--- | :--- | :---: | :--- | :--- |
| `E2E-POS-01` | Venta de contado 100% USD aplicando `offer_price_usd` | `OPERATOR` | Añadir producto con oferta divisas al carrito, seleccionar pago 100% USD (ej. `Zelle` o `Efectivo USD`) y cobrar | Aplica/sugiere `offer_price_usd`, genera comprobante `VTA-*`, descuenta stock y muestra diálogo de ticket |
| `E2E-POS-02` | Venta de contado con pagos mixtos (USD + VES) | `ADMIN` | Añadir producto al carrito, dividir pago entre método USD (ej. `Efectivo USD`) y método VES (ej. `Punto de Venta`) | Aplica precio regular `sale_price` (no oferta divisas), cubre total en USD equivalente y confirma venta `MIXED` |
| `E2E-POS-03` | Vista previa y estructura del comprobante térmico 58 mm | `ADMIN` | Abrir comprobante recién emitido (`SaleReceiptDialog`) | Muestra número de comprobante, detalle de ítems, desglose de métodos de pago y botón de impresión térmica 58 mm |
| `E2E-POS-04` | Anulación de venta confirmada (exclusivo `ADMIN`) | `ADMIN` | Anular la venta desde historial con motivo obligatorio | Venta cambia a `CANCELLED`, el stock se revierte automáticamente (`ENTRY`) y aparece en auditoría/kardex |
| `E2E-POS-05` | Resumen Diario de Caja | `ADMIN` | Consultar Dashboard / Resumen Diario de Caja tras ventas | Refleja totales por moneda y método de pago excluyendo ventas anuladas |

---

## 5. Clientes y Cuentas por Cobrar (CxC) (`05-clientes-cxc.spec.ts`)

| ID | Caso de Prueba | Rol | Pasos Resumidos | Resultado Esperado |
| :--- | :--- | :---: | :--- | :--- |
| `E2E-CXC-01` | Alta de cliente nuevo | `OPERATOR` | Crear cliente desde `/cobrar` con nombre, documento y teléfono | Cliente queda registrado y seleccionable en POS crédito |
| `E2E-CXC-02` | Venta a crédito en moneda única USD | `OPERATOR` | En `/pos`, seleccionar condición `CREDIT`, cliente y moneda `USD`; confirmar venta | Genera cuenta por cobrar en `/cobrar` fijada en 100% USD con saldo pendiente igual al total |
| `E2E-CXC-03` | Abono parcial y liquidación en la misma moneda | `OPERATOR` | Registrar abono parcial en USD (ej. `Zelle`) y luego abono por el saldo restante | Saldo disminuye en cada abono, método restringido a la misma moneda de la deuda y estado cambia a `PAID` al liquidar |

---

## 6. Proveedores, Compras y Cuentas por Pagar (CxP) (`06-compras-cxp.spec.ts`)

| ID | Caso de Prueba | Rol | Pasos Resumidos | Resultado Esperado |
| :--- | :--- | :---: | :--- | :--- |
| `E2E-COMP-01` | Alta de proveedor | `ADMIN` | Crear proveedor desde `/compras` | Proveedor disponible para nuevas compras |
| `E2E-COMP-02` | Alta rápida de producto desde `/compras` | `ADMIN` | Dentro del formulario de nueva compra, abrir modal "Nuevo producto" sin código | Crea producto `INT-XXXX`, lo preselecciona inmediatamente en la línea de compra sin perder el borrador |
| `E2E-COMP-03` | Ciclo `DRAFT` → `CONFIRMED` con entrada de inventario y CxP | `ADMIN` | Guardar compra a crédito en borrador y luego confirmarla | Estado pasa a `CONFIRMED`, suma automáticamente la cantidad al stock (`ENTRY`) y genera deuda en CxP |
| `E2E-COMP-04` | Abono a proveedor en CxP | `ADMIN` | Registrar pago parcial/total sobre la obligación CxP generada | Saldo pendiente de la factura disminuye sin modificar el stock de inventario |
