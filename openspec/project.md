# Proyecto: Sistema de Gestión e Inventario para Ferretería (MVP Enero)

## Propósito
Aplicación web local (*offline-first* en Windows) para una ferretería minorista en Venezuela. Centraliza catálogo, precios bimoneda (USD/VES), control estricto de inventario, importación desde Excel, POS de contado (con pagos mixtos), Cuentas por Cobrar (moneda única) y Compras/Cuentas por Pagar.

## Stack Tecnológico
- **Frontend:** React + Vite + Tailwind CSS (`frontend/`, base visual clonada de Lovable).
- **Backend:** Java + Spring Boot (API REST, arquitectura limpia por módulos, Flyway para migraciones SQL).
- **Base de Datos:** PostgreSQL local (sin exposición a Internet).

## Fuentes de Contexto Obligatorias
Antes de redactar cualquier propuesta (`propose`) o implementar (`apply`), consultar:
- `docs/context/01-reglas-negocio.md` (permisos `ADMIN`/`OPERATOR`, reglas financieras y Fuera de Alcance).
- `docs/context/02-modelo-datos.md` (esquema PostgreSQL, precisión `NUMERIC(14,4)` y `NUMERIC(16,6)`).
- `docs/context/03-excel-cliente.md` (estructura real del Excel y plantilla oficial).
- `docs/context/04-guia-ui-lovable.md` (reglas de migración de UI y módulos a ocultar).

## Invariantes del Dominio (NO VIOLAR)
1. **Precisión:** `BigDecimal` en Java y `NUMERIC` en PostgreSQL. Prohibido `float`/`double`.
2. **Inventario:** Prohibido editar `product_stock` directamente. Todo movimiento pasa por `inventory_movements` en `@Transactional` y bloquea `quantity_base < 0`.
3. **Pagos:** Ventas de contado (`CASH`) admiten **pagos mixtos** (`sale_payments`). Ventas a crédito (`CREDIT` / CxC) son estrictamente en **moneda única** (100% USD o 100% VES).
4. **Inmutabilidad:** Cambiar tasas, costos o precios jamás altera documentos históricos confirmados.
5. **Seguridad:** Permisos validados en backend por rol (`ADMIN` / `OPERATOR`), nunca solo en frontend.
6. **Integración n8n:** Todo desarrollo, modificación, validación o prueba de flujos de n8n debe hacerse exclusivamente a través del servidor MCP `n8n-mcp` configurado.