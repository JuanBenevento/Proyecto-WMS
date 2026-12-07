# Delta Spec — Warehouse, Handling Unit & Physical Location

> **Change**: warehouse-hu-location
> **Status**: NEW CAPABILITY + MODIFIED capabilities (inventory-receipt, inventory-allocation, inventory-movement)
> **Artifact Mode**: `openspec`
> **Domain**: warehouse / inventory
> **Source**: approved proposal `openspec/changes/warehouse-hu-location/proposal.md`

---

## MODIFIED Requirements

### Requirement: Canonical Physical Model `Material → Lot → HU → Location`

The system MUST adopt the canonical chain `Material (Product) → Lot → HandlingUnit → Location`,
where every stored quantity is traceable through that chain. `Lot` and `InventoryItem`
MUST hold a persistent foreign-key relation to their `HandlingUnit`, and the
`HandlingUnit` MUST be the single owner of its current physical `Location`.
LPN MUST identify the `HandlingUnit`, not act as the primary key of inventory stock.

#### Scenario: Full traceability after reception

- GIVEN a reception of 120 kg of material "HARINA-0001" lot "L-2026-041" into HU "LPN-9001"
- WHEN the reception transaction commits
- THEN querying HU "LPN-9001" MUST return its material, lot, quantity, and current location
- AND querying lot "L-2026-041" MUST resolve to HU "LPN-9001" and its location
- AND `inventory_items` MUST reference the HU by foreign key instead of using `lpn` as primary key

#### Scenario: HU owns its location

- GIVEN HU "LPN-9001" stored at location "A-01-02-03"
- WHEN the HU is moved to location "B-02-01-01"
- THEN the HU's current location MUST be "B-02-01-01"
- AND the occupancy of "A-01-02-03" MUST decrease and the occupancy of "B-02-01-01" MUST increase
  in the same transaction

### Requirement: Unified Reception

The system MUST unify reception of raw materials and finished goods through one
transactional core use case, parameterized by configurable material profiles.
The legacy endpoints `POST /api/v1/inventory/receive` and
`POST /api/v1/inventory/receipts` MUST both delegate to this same core use case
and MUST produce the same canonical model (`Lot` + HU + stock + movement).
Legacy request/response contracts MUST keep working with new fields optional.

#### Scenario: Both legacy flows converge

- GIVEN the same material, lot data, quantity, and target location
- WHEN a reception is performed via `POST /inventory/receive`
  and an equivalent one via `POST /inventory/receipts`
- THEN both MUST result in the same canonical state: one `Lot`, one `HandlingUnit`,
  stock referencing that HU, and one inventory movement
- AND no partial state MUST remain if any step fails (single transaction)

#### Scenario: Reception validates before persisting

- GIVEN a reception command with an unknown material profile, an expired lot, a
  nonexistent location, or a location without capacity
- WHEN the reception is attempted
- THEN the system MUST reject it with a domain-specific error
- AND no lot, HU, stock, or movement rows MUST be created

### Requirement: Reliable Allocation (FIFO / FEFO)

The system MUST base FIFO on the lot's real `receivedAt` date, FEFO on the lot's real
expiry date, and every allocation decision on effective availability
(quantity actually present in non-expired, allocatable HUs). The placeholder
availability currently returned by the allocation strategies MUST be removed.

#### Scenario: FIFO uses real reception order

- GIVEN lot "L-001" received on 2026-01-10 and lot "L-002" received on 2026-02-15 for the same material
- WHEN an allocation strategy runs with FIFO policy
- THEN "L-001" MUST be consumed before "L-002"

#### Scenario: FEFO uses real expiry

- GIVEN lot "L-003" expires 2026-06-01 and lot "L-004" expires 2026-05-01 for the same material
- WHEN an allocation strategy runs with FEFO policy
- THEN "L-004" MUST be allocated before "L-003"

#### Scenario: No over-allocation

- GIVEN an allocatable quantity of 40 units across all HUs of a material
- WHEN an order requests 100 units
- THEN the allocation MUST reserve at most 40 units
- AND the reservation MUST NOT exceed the sum of stock physically linked to allocatable HUs

### Requirement: Tenant Isolation of the New Model

All new tables (`warehouses`, `handling_units`, extended `locations`, extended
`inventory_items`) MUST carry `tenant_id`, and every query and operation over the
new model MUST remain isolated per tenant, honoring the existing fail-closed
schema isolation. Backfill of legacy rows MUST be executed per tenant with an
exception report before any constraint is hardened.

#### Scenario: Cross-tenant read is rejected

- GIVEN tenant "A" owns warehouse "W-A" and tenant "B" owns warehouse "W-B"
- WHEN a request authenticated for tenant "A" tries to read or move HUs of warehouse "W-B"
- THEN the operation MUST fail closed

---

## ADDED Requirements

### Requirement: Warehouse Aggregate

The system MUST provide a `Warehouse` aggregate per tenant. A tenant MAY own more
than one warehouse. Every `Location` MUST belong to exactly one `Warehouse`.

| Attribute | Type | Description |
|-----------|------|-------------|
| `warehouseId` | UUID (PK) | Unique identifier |
| `code` | String | Business code, unique per tenant |
| `name` | String | Human-readable name |
| `tenantId` | String | Owner tenant |
| `active` | boolean | Soft activation flag |

#### Scenario: Warehouse created per tenant

- GIVEN tenant "A" without warehouses
- WHEN an admin creates warehouse "DEP-01" for tenant "A"
- THEN the warehouse MUST be persisted with `tenant_id = "A"`
- AND tenant "B" MUST NOT see it

### Requirement: LocationType Separate from ZoneType

The system MUST introduce `LocationType` (`SELECTIVE`, `PENETRABLE`, `FLOOR`) as the
physical storage geometry of a location, independent from `ZoneType`, which keeps
its current role as environmental/operational condition
(`DRY_STORAGE`, `COLD_STORAGE`, `RECEIVING_AREA`, …).

#### Scenario: Selective rack location

- GIVEN a location configured as `SELECTIVE` with aisle "A", column "01", level "02"
- WHEN the location is persisted
- THEN its `location_type` MUST be `SELECTIVE` and its `zone_type` MAY independently be `DRY_STORAGE`

#### Scenario: Existing zones keep working

- GIVEN locations created before this change with only `ZoneType`
- WHEN the V4+ migration backfills them
- THEN each location MUST receive a default `LocationType` without changing its `ZoneType`

### Requirement: Physical Addressing

The system MUST generate and store a deterministic physical address for storage
locations from warehouse, aisle, column, and level (e.g. `DEP-01-A-01-02-03`),
and the address MUST be unique per warehouse.

#### Scenario: Address generated from coordinates

- GIVEN warehouse "DEP-01", aisle "A", column "01", level "02"
- WHEN the location is created
- THEN its address MUST be deterministic and unique inside "DEP-01"

### Requirement: Handling Unit (HU) Aggregate

The system MUST provide a `HandlingUnit` aggregate. The LPN identifies the HU.
The HU owns its current location and its homogeneous content.

| Attribute | Type | Description |
|-----------|------|-------------|
| `huId` | UUID (PK) | Unique identifier |
| `lpn` | String | License plate number, unique per tenant |
| `warehouseId` | UUID (FK) | Owning warehouse |
| `currentLocationCode` | String (FK) | Current physical location (nullable only while receiving/dispatching) |
| `content` | HU content | Exactly one material; in the MVP, exactly one lot unless an explicit material policy allows lot mixing |
| `status` | HU status | Lifecycle (e.g. `RECEIVING`, `STORED`, `PICKING`, `DISPATCHED`, `BLOCKED`) |

#### Scenario: Homogeneous HU

- GIVEN HU "LPN-9001" containing material "HARINA-0001" lot "L-2026-041"
- WHEN a reception attempts to add material "AZUCAR-0002" to "LPN-9001"
- THEN the operation MUST be rejected with a homogeneity violation

#### Scenario: Lot-mixing policy

- GIVEN material "HARINA-0001" has an explicit policy allowing mixed lots in one HU
- WHEN a reception adds lot "L-2026-042" of the same material to HU "LPN-9001"
- THEN the operation MUST be accepted and the HU content MUST track both lots

### Requirement: Material Profiles and Unit Conversions

The system MUST support configurable material profiles that declare the material's
unit of measure (`KG`, `UNIT`, `CASE`, `PALLET`) and explicit conversion factors
where applicable. Reception MUST reject quantities whose conversion is missing or
ambiguous, with documented decimal precision.

#### Scenario: kg reception

- GIVEN material "HARINA-0001" with profile unit `KG`
- WHEN 120.5 kg are received
- THEN the quantity MUST be stored with the declared decimal precision

#### Scenario: Missing conversion rejected

- GIVEN material "PIEZAS-0003" with profile unit `UNIT` and no case conversion configured
- WHEN a reception of 5 `CASE` is attempted
- THEN the reception MUST be rejected with a conversion-not-configured error

### Requirement: Persistent, Consistent Capacity

The system MUST persist and maintain location capacity (`maxWeight`, `maxVolume`,
`currentWeight`, `currentVolume`) transactionally on every reception, HU move, and
dispatch, so that occupancy remains consistent after any sequence of operations and
page reloads. Concurrent receptions targeting the same location MUST be serialized
by optimistic locking (`version`) and a capacity check inside the receiving transaction.

#### Scenario: Capacity stays consistent after moves

- GIVEN location "A-01-02-03" at 80% weight capacity holding HU "LPN-9001"
- WHEN "LPN-9001" is moved out
- THEN the location occupancy MUST return to its pre-reception baseline
- AND the destination location MUST reflect the added weight and volume

#### Scenario: Concurrent reception above capacity

- GIVEN location "A-01-02-03" with capacity for exactly one more HU
- WHEN two receptions targeting it commit concurrently
- THEN exactly one MUST succeed and the other MUST fail with a capacity violation

### Requirement: HU Movements

The system MUST implement HU movements that transfer the complete HU: stock and
content stay inside the HU, only the HU's current location changes, and both origin
and destination capacity are updated in the same transaction. Material/lot
traceability MUST live in the HU content.

#### Scenario: Move a full HU

- GIVEN HU "LPN-9001" at "A-01-02-03" containing lot "L-2026-041"
- WHEN it is moved to "B-02-01-01"
- THEN no stock rows MUST change ownership or lot
- AND an inventory movement record MUST exist for the relocation
- AND the HU's current location MUST be "B-02-01-01"

### Requirement: Migration V4+ and Backfill

All schema changes MUST be delivered as new immutable Flyway migrations starting at
`V4`. The migration MUST: create `warehouses` and `handling_units`; extend
`locations` with `location_type`, `warehouse_id` and addressing columns; extend
`inventory_items` with lot/HU foreign keys; create one default `Warehouse` per
tenant; translate existing LPNs into HUs; link or create legacy lots; recompute
capacity; and validate orphans. `NOT NULL` hardening MUST happen only after the
backfill is verified per tenant.

#### Scenario: Legacy LPN becomes an HU

- GIVEN `inventory_items` has an existing row with `lpn = "LPN-0001"`
- WHEN the backfill runs
- THEN an `handling_units` row with `lpn = "LPN-0001"` MUST exist
- AND the inventory item MUST reference it by foreign key

#### Scenario: Orphan report before hardening

- GIVEN legacy rows whose LPN, lot, or location cannot be unambiguously reconciled
- WHEN the backfill runs
- THEN those rows MUST be reported as exceptions
- AND constraints MUST NOT be hardened until the report is empty per tenant

### Requirement: API Compatibility

The existing routes `/api/v1/locations`, `POST /api/v1/inventory/receive`,
`POST /api/v1/inventory/receipts` and related responses MUST keep working during
the migration window. New fields MUST be additive and optional; deprecated
behaviors MUST be documented.

#### Scenario: Existing client keeps working

- GIVEN a client sending the exact request body used before this change
  to `POST /inventory/receive`
- WHEN the reception is processed
- THEN the response MUST keep the legacy shape (new fields optional/additive)
  and the operation MUST produce the canonical model internally

---

## Out of Scope (non-goals, from the approved proposal)

- Mixed pallets (one HU containing several materials)
- Nested HUs (HU inside HU)
- Advanced slotting
- Automatic relocation
- Complex extraction optimization in penetrable locations
