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
| T1 | — | Spec openspec (`specs/warehouse-hu-location/spec.md`) | pendiente |
| T2 | — | `design.md` y `tasks.md` del change | pendiente |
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
