# Tasks — warehouse-hu-location

> Espejo ODD: `odd/tasks/warehouse-hu-location.md` · Espec: `specs/warehouse-hu-location/spec.md` · Diseño: `design.md`

## Phase 1 — Warehouse, LocationType, direcciones y backfill (V4+)

- [ ] 1.1 Espejo feature doc + spec + design revisados por el usuario (hecho)
- [ ] 1.2 `V4__warehouse_and_handling_units.sql`: `warehouses`, `handling_units`, `locations.location_type`/`warehouse_id`, `inventory_items.hu_id`/`lot_id`/`id` (S1,S2,S8)
- [ ] 1.3 Agregado `Warehouse` (dominio + casos de uso + adaptadores + REST aditivo) (S1)
- [ ] 1.4 `LocationType` en dominio/entidad/DTO; default derivado de `ZoneType` (S2)
- [ ] 1.5 Dirección física generada y única por warehouse (S2)
- [ ] 1.6 `V5__backfill_warehouse_hu.sql`: warehouse por tenant, HU desde LPN, lotes legado, recálculo capacidad, reporte de huérfanos (S8,S15)
- [ ] 1.7 Tests de integración de migración V4/V5 (Testcontainers)

## Phase 2 — HU, identidad/FKs y capacidad

- [ ] 2.1 Agregado `HandlingUnit` con contenido homogéneo y política por material (S3,S4)
- [ ] 2.2 `InventoryItem` con FK a HU/lote; LPN deja de ser PK de negocio (S3)
- [ ] 2.3 Capacidad persistente transaccional (deltas + optimistic locking); fix del bug de hidratación (S13)
- [ ] 2.4 Movimiento de HU completa con capacidad de origen/destino (S10,S13)
- [ ] 2.5 `V6__harden_constraints.sql` tras backfill limpio (S8)
- [ ] 2.6 Tests: homogeneidad, política, capacidad, concurrencia, movimiento

## Phase 3 — Recepción canónica y fachadas compatibles

- [ ] 3.1 `MaterialProfile` con unidad de medida y conversiones (kg/unidades/cajas/pallets) (S6)
- [ ] 3.2 `ReceiveMaterialUseCase` transaccional único (valida perfil/lote/ubicación/capacidad → lote+HU+stock+movimiento) (S5,S9)
- [ ] 3.3 Fachadas: `/inventory/receive` (InboundService) y `/inventory/receipts` (RegisterReceiptService) delegan al caso de uso (S5,S8,S12)
- [ ] 3.4 Tests contractuales: ambos endpoints → mismo modelo canónico; sin estados parciales (S12)

## Phase 4 — FIFO/FEFO real, frontend y cierre

- [ ] 4.1 FIFO por `receivedAt`; FEFO por vencimiento real; disponibilidad efectiva (sin placeholder 100) (S7,S14)
- [ ] 4.2 Frontend: modelos/DTO nuevos, recepción con LPN→HU, listado/movimiento de HUs, ubicaciones con `locationType` (S6)
- [ ] 4.3 Pruebas de aislamiento multi-tenant sobre el modelo nuevo (S15)
- [ ] 4.4 Docs: `CURRENT_STATE.md`, `README.md`, `ARCHITECTURE.md`, deprecaciones documentadas
- [ ] 4.5 Suite completa `mvnw clean verify` en verde + reconciliación openspec
