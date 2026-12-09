# Design — Warehouse, HU y ubicación física

> **Change**: warehouse-hu-location · **Estado**: diseño sobre propuesta aprobada
> Convenciones del repo: arquitectura hexagonal/DDD, package `com.juanbenevento.wms`,
> migraciones Flyway inmutables, aislamiento multi-tenant por schema fail-closed.

## 1. Modelo de dominio objetivo

```
Warehouse (aggregate root)
 └─ Location (entity, FK warehouse_id)
      ├─ locationType: SELECTIVE | PENETRABLE | FLOOR   (geometría física, NUEVO)
      ├─ zoneType: ZoneType (existente, condición ambiental/operativa)
      └─ dirección física generada: {warehouse}-{aisle}-{column}-{level}

HandlingUnit (aggregate root, NUEVO)
 ├─ huId (UUID PK), lpn (único por tenant)
 ├─ warehouseId (FK), currentLocationCode (FK → locations)
 ├─ content: HUContent (material + política de lote)
 │    ├─ homogeneous: material único + un lote (MVP default)
 │    └─ policy-driven: material único + varios lotes (si el perfil lo permite)
 ├─ status: RECEIVING | STORED | PICKING | DISPATCHED | BLOCKED
 └─ version (optimistic locking)

Product (Material, existente) → Lot (existente, agregar receivedAt confiable)
InventoryItem (modificado): FK a hu_id y lot_id; deja de usar lpn como PK de negocio
```

Decisiones:

- **D1 — LPN migra de identidad de stock a identidad de HU.** `inventory_items`
  conserva columna `lpn` durante la ventana de compatibilidad pero gana `hu_id`
  NOT NULL al finalizar el backfill. La PK técnica de `inventory_items` cambia a
  un `id` UUID con la PK actual `(lpn)` convertida en índice único temporal.
- **D2 — HU homogénea por defecto, política por material.** `MaterialProfile`
  declara `lotMixingAllowed` (default false). La validación vive en el dominio
  (`HandlingUnit.addContent`), no en el servicio.
- **D3 — Recepción como único caso de uso transaccional** `ReceiveMaterialUseCase`:
  valida perfil/lote/ubicación/capacidad → crea o reutiliza `Lot` → crea/reutiliza
  HU con LPN → persiste stock + movimiento en una transacción. `InboundService`
  (`/receive`) y `RegisterReceiptService` (`/receipts`) se vuelven fachadas que
  mapean sus request/response actuales hacia este caso de uso.
- **D4 — Capacidad transaccional.** La ocupación deja de recalcularse desde items
  hidratados (bug conocido de `Location.consolidateLoad` con `fromRepository` sin
  Product): `currentWeight/currentVolume` se actualizan con deltas en la misma
  transacción del movimiento, y `version` serializa recepciones concurrentes.
- **D5 — Asignación real.** `FifoAllocationStrategy` ordena por `Lot.receivedAt`;
  `FefoAllocationStrategy` por `Lot.expiryDate`; la disponibilidad se calcula desde
  el stock real ligado a HUs asignables (no placeholder 100).
- **D6 — Zona vs tipo.** `ZoneType` no cambia; `LocationType` es columna nueva con
  default derivado (`zone_type` almacenable → FLOOR si es área operativa,
  SELECTIVE si es posición de rack) y luego editable.

## 2. Migraciones (V4+)

| Migración | Contenido |
|---|---|
| `V4__warehouse_and_handling_units.sql` | tablas `warehouses`, `handling_units`; `locations` + `location_type`, `warehouse_id` (nullable durante backfill), `aisle/column/level` ya existen; `inventory_items` + `hu_id`, `lot_id` (nullable durante backfill), `id` UUID nuevo; índices por tenant |
| `V5__backfill_warehouse_hu.sql` | warehouse default por tenant; HU desde LPN existente; vínculo/creación de lotes legado; recálculo de capacidad; tabla de excepciones (huérfanos) |
| `V6__harden_constraints.sql` | NOT NULL/FK definitivos sobre `hu_id`, `warehouse_id` — solo si V5 no reporta huérfanos |

Reglas: migraciones inmutables, aditivas; rollback = no lectura nueva (columnas
conservadas); cada paso verificado contra Testcontainers como en B1.

## 3. API

- Nuevos endpoints (aditivos): `GET/POST /api/v1/warehouses`,
  `GET /api/v1/handling-units?warehouse=`, `POST /api/v1/handling-units/{lpn}/move`.
- Existentes sin romper: `/locations` (gana `locationType` y dirección como campos
  opcionales de respuesta), `/inventory/receive` y `/inventory/receipts` (mismos
  request/response, campos nuevos opcionales; deprecación documentada, no eliminación).
- Frontend Angular: módulos `location` e `inventory` — modelos/DTO con campos
  opcionales nuevos; formularios de recepción y movimiento muestran LPN→HU.

## 4. Riesgos y mitigaciones (del proposal)

- Backfill ambiguo → reporte de excepciones por tenant antes de endurecer (V5→V6).
- Concurrencia de capacidad → validación en transacción + `version` optimista (D4).
- Divergencia de contratos → fachada común (D3) + pruebas contractuales que corren
  el mismo comando por ambos endpoints y comparan estado final.
- Conversiones → factores explícitos por perfil; rechazo si falta conversión.

## 5. Pruebas

- Unitarias de dominio: HU homogénea, política de lote, dirección, capacidad.
- Integración (Testcontainers, convención B1): migraciones V4-V6, roundtrip JPA,
  recepción atómica (rollback ante fallo), movimiento de HU con capacidad, aislamiento tenant.
- Contractuales: `/receive` vs `/receipts` producen el mismo modelo canónico.
- Asignación: FIFO por `receivedAt`, FEFO por vencimiento, no sobre-asignación.
