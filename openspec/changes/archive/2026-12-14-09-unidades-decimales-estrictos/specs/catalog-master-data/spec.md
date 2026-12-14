# Spec Delta: catalog-master-data

## MODIFIED Requirements

### Requirement: Gestión y datos semilla de unidades de medida
El sistema SHALL mantener un catálogo de unidades (`units`) con nombre único, abreviatura y bandera `allows_fraction`, inicializado con las unidades base del negocio (solo enteros: `Unidad`/`UND`, `Galón`/`GAL`, `Caja`/`CAJ`, `Paquete`/`PAQ`, `Rollo`/`ROL`, `Cuarto`/`1/4 GAL`, `Cuñete`/`CUN`, `Saco`/`SAC`, `Par`/`PAR`; fraccionables: `Metro`/`m`, `Kilogramo`/`kg`, `Litro`/`L`) y editable solo por `ADMIN`.

#### Scenario: Consulta de unidades semilla
- **WHEN** un usuario autenticado solicita `GET /api/units`
- **THEN** el backend responde `200 OK` con las unidades registradas (incluyendo `Unidad`/`UND`, `Galón`/`GAL`, `Cuarto`/`1/4 GAL`, `Cuñete`/`CUN`, `Saco`/`SAC` y `Par`/`PAR` con `allowsFraction = false`, y `Metro`/`m`, `Kilogramo`/`kg`, `Litro`/`L` con `allowsFraction = true`)

#### Scenario: Creación de unidad por ADMIN y bloqueo a OPERATOR
- **WHEN** un `ADMIN` envía `POST /api/units` con `name` único, `abbreviation` y `allowsFraction`
- **THEN** el backend persiste la unidad y responde `201 Created`
- **WHEN** un `OPERATOR` envía `POST /api/units` o `PUT /api/units/{id}`
- **THEN** el backend responde `403 Forbidden`

## ADDED Requirements

### Requirement: Sincronización congruente al deshabilitar decimales en una unidad
El sistema SHALL mantener congruencia entre `units.allows_fraction` y `product_units.allows_fraction`, sincronizando automáticamente a `false` todas las presentaciones asociadas cuando un `ADMIN` cambie una unidad a solo enteros (`allowsFraction = false`).

#### Scenario: Deshabilitar decimales en una unidad sincroniza presentaciones existentes
- **WHEN** un `ADMIN` actualiza una unidad mediante `PUT /api/units/{id}` cambiando `allowsFraction` de `true` a `false`
- **THEN** el backend actualiza la unidad y actualiza automáticamente `allows_fraction = false` en todas las filas de `product_units` que referencian dicha unidad
