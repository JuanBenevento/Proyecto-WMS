# Feature: Warehouse, HU y ubicación física (warehouse-hu-location)

> **Fuente de verdad de esta feature**: este archivo. Propuesta aprobada:
> `openspec/changes/warehouse-hu-location/proposal.md` (estado: Aprobada para
> especificación y diseño). Espejo Engram: topic `odd/warehouse-hu-location/tasks`.
> Rama de trabajo: se crea desde `dev` (o `feat/real-persistence` si el usuario prefiere).

## Specs

Las citas textuales provienen de `openspec/changes/warehouse-hu-location/proposal.md`
aprobada por el usuario el 2026-12-04 (persistida en Engram como
`sdd/warehouse-hu-location/proposal`).

- **S1** — Modelo canónico: "Adoptar el modelo canónico `Material → Lot → HU → Location`."
- **S2** — Tipos de ubicación: "Incorporar ubicaciones `SELECTIVE`, `PENETRABLE` y `FLOOR`, manteniendo `ZoneType` como condición ambiental u operativa independiente."
- **S3** — LPN y HU: "Hacer que el LPN identifique a la HU y que la HU sea dueña de su ubicación física actual."
- **S4** — Homogeneidad: "Exigir una HU homogénea por material y, en el MVP, por lote salvo política explícita."
- **S5** — Recepción unificada: "Unificar la recepción de materias primas y productos terminados mediante perfiles de material configurables y un único núcleo transaccional."
- **S6** — Unidades: "Soportar kg, unidades, cajas y pallets, con conversiones configuradas cuando correspondan."
- **S7** — Asignación: "Basar FIFO en `receivedAt`, FEFO en vencimiento real y toda asignación en disponibilidad efectiva."
- **S8** — Migración y compatibilidad: "Migrar mediante versiones V4+ y conservar temporalmente los endpoints existentes detrás de un caso de uso o fachada común."
- **S9** — Recepción atómica: "La recepción validará material, perfil, lote, ubicación y capacidad antes de persistir, y creará o reutilizará el lote junto con HU/LPN, stock y movimiento en una única operación atómica."
- **S10** — Movimientos: "Los movimientos trasladarán la HU completa y actualizarán su ubicación actual; la trazabilidad del material y lote residirá en el contenido de la HU."
- **S11** — Criterio homogeneidad: "Ninguna HU mezcla materiales y la política de lote se aplica de forma determinista."
- **S12** — Criterio recepción: "La recepción no deja estados parciales y ambos flujos legados producen el mismo modelo canónico."
- **S13** — Criterio capacidad: "Capacidad y ubicación permanecen consistentes después de recepciones y movimientos."
- **S14** — Criterio asignación: "FIFO/FEFO no asignan más que la disponibilidad real."
- **S15** — Criterio aislamiento: "Toda consulta y operación permanece aislada por tenant y es auditable."
- **S16** — Fuera de alcance (no implementar): "Pallets mixtos, HU anidadas, slotting avanzado, reubicación automática y optimización compleja de extracción en ubicaciones penetrables."

## Tasks

| ID | Specs | Ruta | Commit |
|----|-------|------|--------|
| T1 | — | Spec openspec (`specs/warehouse-hu-location/spec.md`) | 7c33c82 |
| T2 | — | `design.md` y `tasks.md` del change | 7c33c82 |
| T3 | S1,S2,S8 | Fase 1: V4+, Warehouse, LocationType, direcciones, backfill | pendiente |
| T4 | S1,S3,S4,S13 | Fase 2: HU, identidad/FKs, capacidad persistente | pendiente |
| T5 | S5,S9,S12 | Fase 3: recepción canónica + fachada común compatible | pendiente |
| T6 | S6,S7,S10,S13,S14 | Fase 4: FIFO/FEFO real, unidades, frontend, pruebas | pendiente |

## Log

- **L1** (2026-12-07): "me gustaria seguir con lo de la propuesta 2" — el usuario pide
  continuar con el ítem 2 del informe de estado: la propuesta `warehouse-hu-location`
  (ítem 2 de la lista de pendientes reportada). Propuesta aprobada para especificación
  y diseño; `spec.md` de openspec vacío.
- **L2** (2026-12-04, contexto previo): propuesta creada y persistida en Engram
  (`sdd/warehouse-hu-location/proposal`, obs #1560); exploración del núcleo actual en
  obs #1559. Instrucciones vigentes: compatibilidad API cuando sea posible, migraciones
  nuevas desde V4+, alcance MVP aprobado.
- **L3** (2026-12-07): Especificación, diseño y plan escritos y commiteados en rama nueva
  `feat/warehouse-hu-location` (desde `feat/real-persistence`), commit `7c33c82`.
  Explorador delegado `gentle-ai-explore` no disponible (fallo de arranque, no reintentado);
  exploración inline acotada. Siguiente: Fase 1 (T3).
- **L4** (2026-12-07, T3 Fase 1 implementada, sin commit — el commit lo decide el orquestador):
  ítems 1.2–1.7 completos. V4 crea `warehouses`, `handling_units` y extiende `locations`
  (`location_type` NOT NULL con regla de default D6, `warehouse_id` nullable, `physical_address`)
  e `inventory_items` (`id`, `hu_id`, `lot_id` nullable — el swap de PK y el endurecimiento van en
  Fase 2/V6). V5 es idempotente y set-based: warehouse default `DEFAULT` por tenant, asignación de
  locations solo si hay exactamente un warehouse (ambigüedad → reporte), dirección física
  `{warehouse}-{aisle}-{column}-{level}` con índice único parcial por warehouse (duplicados →
  NULL + excepción), HU `STORED` desde LPNs con ubicación existente, enlace de lotes por
  (product_sku, batch_number) único, y recálculo de capacidad desde stock real. Agregado Warehouse
  con REST aditivo `GET/POST /api/v1/warehouses` + `GET /{id}`, tenant fail-closed desde
  TenantContext. `LocationType` derivado en dominio; `LocationResponse` gana `locationType` y
  `physicalAddress` (compat: constructores previos intactos). Desviaciones: FK
  `current_location_code` se crea igual (con reconciliación previa, no rompe), y
  `CreateLocationRequest` gana `warehouseId` opcional para poder generar dirección en runtime.
  Tests: RED observado (8 fallos de migración; luego compilación de agregado) → GREEN
  FlywayV4V5MigrationIntegrationTest 8/8 y WarehouseLocationAggregateIntegrationTest 8/8;
  corrida completa accidental posterior también 100% verde (preserva B1). Docker levantado
  para Testcontainers.
