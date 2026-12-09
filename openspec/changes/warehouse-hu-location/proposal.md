# Propuesta: Warehouse, HU y ubicación física

## Estado

**Aprobada** para especificación y diseño.

## Intención

Corregir el núcleo físico del WMS multi-tenant. El modelo actual no posee un agregado `Warehouse` ni una entidad `HandlingUnit` (HU), `Location` no distingue el tipo físico de almacenamiento, el LPN cumple indebidamente la función de identidad de inventario, existen dos recepciones incompatibles, `Lot` e `InventoryItem` no mantienen una relación persistente y FIFO/FEFO operan con disponibilidad provisional.

## Alcance

- Adoptar el modelo canónico `Material → Lot → HU → Location`.
- Incorporar ubicaciones `SELECTIVE`, `PENETRABLE` y `FLOOR`, manteniendo `ZoneType` como condición ambiental u operativa independiente.
- Hacer que el LPN identifique a la HU y que la HU sea dueña de su ubicación física actual.
- Exigir una HU homogénea por material y, en el MVP, por lote salvo política explícita.
- Unificar la recepción de materias primas y productos terminados mediante perfiles de material configurables y un único núcleo transaccional.
- Soportar kg, unidades, cajas y pallets, con conversiones configuradas cuando correspondan.
- Basar FIFO en `receivedAt`, FEFO en vencimiento real y toda asignación en disponibilidad efectiva.
- Migrar mediante versiones V4+ y conservar temporalmente los endpoints existentes detrás de un caso de uso o fachada común.

## Capacidades

### Nuevas

- `warehouse-hu-location`: depósitos, direccionamiento físico, capacidad, HU, ubicación, trazabilidad y movimientos.

### Modificadas

- Recepción, lotes, inventario, asignación FIFO/FEFO, auditoría y aislamiento por tenant.

## Fuera de alcance

Pallets mixtos, HU anidadas, slotting avanzado, reubicación automática y optimización compleja de extracción en ubicaciones penetrables.

## Enfoque

La recepción validará material, perfil, lote, ubicación y capacidad antes de persistir, y creará o reutilizará el lote junto con HU/LPN, stock y movimiento en una única operación atómica. Los movimientos trasladarán la HU completa y actualizarán su ubicación actual; la trazabilidad del material y lote residirá en el contenido de la HU.

## Riesgos y mitigaciones

| Riesgo | Mitigación |
|---|---|
| Backfill ambiguo de LPN, lote o ubicación | Reconciliación por tenant, reporte de excepciones y endurecimiento gradual de restricciones |
| Sobreocupación concurrente | Validación transaccional de capacidad y control de concurrencia |
| Divergencia entre endpoints de recepción | Fachada común y pruebas contractuales sobre resultados equivalentes |
| Conversión incorrecta de unidades | Factores explícitos por material, precisión decimal y rechazo cuando falte conversión |

## Criterios de éxito

- Ninguna HU mezcla materiales y la política de lote se aplica de forma determinista.
- La recepción no deja estados parciales y ambos flujos legados producen el mismo modelo canónico.
- Capacidad y ubicación permanecen consistentes después de recepciones y movimientos.
- FIFO/FEFO no asignan más que la disponibilidad real.
- Toda consulta y operación permanece aislada por tenant y es auditable.
