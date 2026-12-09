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
| T3 | S1,S2,S8 | Fase 1: V4+, Warehouse, LocationType, direcciones, backfill | 2e86f54 |
| T4 | S1,S3,S4,S13 | Fase 2: HU, identidad/FKs, capacidad persistente | 34de482 |
| T5 | S5,S9,S12 | Fase 3: recepción canónica + fachada común compatible | 43af917, f6e9ca8 |
| T6 | S6,S7,S10,S13,S14 | Fase 4: FIFO/FEFO real, unidades, frontend, pruebas | en marcha (4.1: 74b2d95; 4.2: 2a0c65d, 2a1f700; 4.3: 30/30 verdes con Docker; 4.4: fe9680a; 4.5: mvnw clean verify en curso via gentle-ai-verify) |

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
- **L4** (2026-12-07): Fase 1 (T3) implementada por writer, commiteada `2e86f54`; spot check
  47/47 verde; evaluación nativa riesgo medio, revisión no vencida.
- **L5** (2026-12-07): Fase 2 (T4) implementada por writer, commiteada `34de482`; spot check
  ~110 tests verde; evaluación nativa riesgo medio, revisión no vencida. Nota: quedan dos
  stashes sin descartar (stash@{0} snapshot del writer NO idéntico al árbol; stash@{1}
  preexistente de dev) — decidir en próxima sesión.
- **L6** (2026-12-07): Sesión cerrada a pedido del usuario durante Fase 3 (T5). El primer
  writer de T5 hizo timeout por comando Maven bloqueante SIN dejar cambios de código; su
  reanudación fue cancelada limpiamente al arrancar (0 turnos). El árbol quedó en `34de482`
  limpio (solo `odd/tasks/real-persistence.md` modificado, preexistente y ajeno). Siguiente
  sesión: reconciliar y relanzar T5 (Fase 3, ítems 3.1–3.4) desde cero, con la corrección de
  no ejecutar Maven bloqueante (lotes de 2–4 clases de test por comando).
- **L7** (2026-12-08): T5 Fase 3 ejecutada. 3.1 `MaterialProfile` (perfil de medida,
  conversiones, `lotMixingAllowed`) commiteado `43af917` con prueba de unidad verde.
  3.2 `ReceiveMaterialUseCase` (recepción transaccional única: valida perfil/lote/ubicación/
  capacidad, crea o reutiliza lote, HU con LPN, stock, item y movimiento en una transacción,
  fallo cerrado por tenant) y 3.3 fachadas (`InboundService` `/receive`,
  `RegisterReceiptService` `/receipts` delegan al caso de uso; mismo modelo canonical S12)
  commiteados `f6e9ca8` (enmendado: `InventoryServiceTest` ajustado a la fachada).
  Pruebas unitarias verdes: `MaterialProfileTest`, `InboundServiceTest`,
  `InventoryServiceTest`. 3.4 `ReceptionCanonicalIntegrationTest` (contrato `/receive` vs
  `/receipts`, reuso de lote, conversion de unidades, sin estados parciales) escrita y
  compilada, pero NO ejecutable en este entorno: no hay Docker para Testcontainers.
- **L8** (2026-12-08): T6 Fase 4 — ítem 4.1 FIFO/FEFO real ejecutado. Eliminado el
  placeholder `100` de disponibilidad en `FifoAllocationStrategy` y
  `FefoAllocationStrategy`: ahora suman la cantidad real de `InventoryItem` vinculado al
  lote (status AVAILABLE). `FifoAllocationStrategy` ordena por `receivedAt` real del lote
  (no por `productionDate`). Agregado `receivedAt` a `Lot` (factory `createReceived`,
  entidad `LotEntity`, migración `V8__lot_received_at.sql`); `ReceiveMaterialService`
  persiste el `receivedAt` real al crear el lote. Pruebas: `FifoAllocationStrategyTest`
  (nuevo: orden, disponibilidad efectiva, no sobre-asignación, excluye expirados) y
  `FefoAllocationStrategyTest` actualizado al nuevo constructor. Tests verdes:
  `LotTest`, `LotStatusTest`, `InventoryMovementTest`, `TemperatureRangeTest`,
  `MaterialProfileTest`, `InboundServiceTest`, `InventoryServiceTest`,
  `FifoAllocationStrategyTest`, `FefoAllocationStrategyTest`.
- **L9** (2026-12-08): T6 Fase 4 — ítem 4.2 frontend completo y compilado (`npm run build` verde).
  4.2a/4.2b: modelos `HandlingUnitModel`, `MaterialProfileModel`, `UnitOfMeasure`; `huId`/`lotId` en
  `InventoryItemModel`; `unit` en recepción. 4.2d: `LocationType` en UI (columna + select).
  4.2c: listado y movimiento de HUs — `HandlingUnitRepository` puerto, `HandlingUnitApiAdapter`
  (endpoints `GET/POST /api/v1/handling-units`), casos de uso `GetHandlingUnitsUseCase` /
  `MoveHandlingUnitUseCase`, componentes `handling-units-list` y `handling-unit-move`, rutas
  en `inventory.routes.ts`.
- **L10** (2026-12-08): Pendiente: 4.3 (tests aislamiento multi-tenant), 4.4 (docs
  CURRENT_STATE/README/ARCHITECTURE + deprecaciones), 4.5 (suite completa `mvnw clean verify`
  — requiere Docker). 3.4 `ReceptionCanonicalIntegrationTest` y `HandlingUnitIntegrationTest`
  (T4) escritos y compilados, no ejecutables sin Docker. Stashes@{0,1} sin descartar.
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
- **L5** (2026-12-07, T4 Fase 2 implementada, sin commit — el commit lo decide el orquestador):
  ítems 2.1–2.6 completos. **2.1** Agregado `HandlingUnit` (huId, lpn único por tenant, warehouseId,
  currentLocationCode nullable solo en RECEIVING/DISPATCHING, status RECEIVING|STORED|PICKING|DISPATCHED|BLOCKED,
  version optimista) con homogeneidad por material y política de lotes en el dominio (`addContent` con hook
  `lotMixingAllowed` para los perfiles de Fase 3, default homogéneo un lote); port `HandlingUnitRepositoryPort` +
  JPA/mapper/adapter + `HandlingUnitService` (tenant fail-closed como WarehouseService) + REST aditivo
  `GET /api/v1/handling-units?warehouse=`, `GET /{lpn}`, `POST /{lpn}/move`. **2.2** `InventoryItem` gana id UUID,
  huId y lotId (constructores/factories públicos previos intactos; se agregaron overloads); decisión: el swap de PK
  lpn→id se DIFIERE (V6 solo endurece id a NOT NULL; entity sigue con lpn como @Id técnica — ver L5-nota abajo).
  **2.3** Fix D4: `Location.fromRepository` conserva la ocupación persistida (el constructor viejo la recalculaba
  y items hidratados sin Product la ponían a cero); `consolidateLoad`/`releaseLoad` pasan a deltas y se agregan
  `applyOccupancyDelta`/`removeOccupancyDelta` (check de capacidad solo al sumar). **2.4** `move` de HU completa en
  una transacción: origen libera, destino valida+carga por deltas, ubicación de la HU actualizada, stock intacto,
  y se registra `InventoryMovement.transfer` por línea de contenido (se reutilizó MovementRepository — decisión
  documentada). **2.5** `V6__harden_constraints.sql`: backfill unívoco `inventory_items.hu_id` desde HUs de V5
  (lpn+tenant), backfill + NOT NULL de `id`; el resto (hu_id/lot_id/warehouse_id NOT NULL) se difiere explícitamente
  a Fase 3 (la recepción unificada creará HU+lote por item; endurecer hoy rompería `/inventory/receive`). V5 deja la
  tabla de excepciones vacía en condiciones de test → V6 justificado. **2.6** Tests RED→GREEN: HandlingUnitTest 9/9
  (homogeneidad, política de lotes, movimientos), LocationTransactionalCapacityTest 5/5 (bug de hidratación,
  deltas), HandlingUnitIntegrationTest 9/9 (capacidad consistente tras move, stock intacto + movimiento registrado,
  recepción concurrente sobre capacidad → exactamente 1 exitosa, aislamiento tenant dominio+REST, roundtrip FK
  id/hu_id/lot_id, V6 en flyway history). PRESERVE: LocationTest 5/5, LocationServiceTest 7/7, InboundServiceTest 4/4,
  InventoryServiceTest 3/3, FlywayV4V5MigrationIntegrationTest 8/8 (fixture adaptado: inserta id, requerido por el
  NOT NULL de V6), WarehouseLocationAggregateIntegrationTest 8/8, FlywaySchemaComplianceTest 1/1,
  TenantFailClosedEndToEndTest 1/1, TenantIsolationIntegrationTest 11/11.
  Hallazgo preexistente (no introducido, resuelto aquí): `InventoryItemEntity` mapeaba lpn @Id con
  `@JdbcTypeCode(SqlTypes.VARCHAR)` + `@Convert(LpnConverter)` — la spec JPA excluye @Convert en @Id, Hibernate lo
  ignora y toda persistencia real fallaba ("Wrap/Unwrap strategy not known for Lpn"); ningún test previo ejercitaba
  ese insert (IdempotencyIntegrationTest está @Disabled). Fix: lpn/batch_number como String en la entity con
  conversión en InventoryMapper (mismo criterio que LotEntity).

- **L11** (2026-12-09): 4.4 Docs actualizadas — `ARCHITECTURE.md` (Flyway V1..V6, diagrama de dominio con Warehouse/HandlingUnit, §8 deprecaciones y compatibilidad), `CURRENT_STATE.md` (módulo `warehouse` COMPLETE, tests de unidad 2026-12-09), `README.md` (funcionalidades ubicación/HU/recepción unificada; API `/api/v1/warehouses` y `/api/v1/handling-units`). Tests de unidad del módulo verdes 2026-12-09 sin Docker.
- **L12** (2026-12-09): 4.3 Integración Testcontainers VERDE con Docker arriba — 30/30 tests en 6 clases (HandlingUnitIntegrationTest 9/9, TenantIsolationIntegrationTest, ReceptionCanonicalIntegrationTest 3/3, WarehouseLocationAggregateIntegrationTest 8/8, FlywayV4V5MigrationIntegrationTest 8/8, TenantFailClosedEndToEndTest 1/1). Dos fallos diagnosticados y corregidos: (a) `/receive` requiere header `Idempotency-Key` (@Idempotent); (b) `LocationCapacityExceededException extends DomainException` → 400, no 5xx; (c) `DaoAuthenticationProvider` re-autenticaba usuario de prueba → 403, resuelto con `@WithMockUser`. También fix en `JwtAuthenticationFilter`: `TenantContext.clear()` en `finally` solo cuando el filtro lo estableció (no borra el contexto seteado por tests sin JWT).
- **L13** (2026-12-09): 4.5 Suite completa `.\mvnw clean verify` — **BUILD SUCCESS, 373 tests, 0 failures, 0 errors, 2 skipped** (gentle-ai-verify, verifier independiente, 03:29 min). `review assess` con `untracked-scope=exclude` → `risk: passive`, `review_due: false` → no review requerida, boundary avanza.
- Abierto: stash@{0} (nuestro, obsoleto de 2e86f54; propongo descartar), stash@{1} (de `dev`, ajeno — no tocar sin OK), carpeta `Microsoft/` sin rastrear (origen desconocido), `odd/tasks/real-persistence.md` modificado (jeno, fuera de commits).
