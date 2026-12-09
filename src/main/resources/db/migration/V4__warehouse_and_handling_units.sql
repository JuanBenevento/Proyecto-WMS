-- =============================================================================
-- Flyway Migration: V4__warehouse_and_handling_units.sql
-- =============================================================================
-- Feature warehouse-hu-location (Fase 1) — S1, S2, S8.
--
-- Purpose: introduces the Warehouse aggregate and the handling_units table
--          (schema only — the HandlingUnit aggregate arrives in Fase 2), and
--          extends locations / inventory_items with the columns the canonical
--          chain Material → Lot → HU → Location needs.
--
-- Notes:
--   * Additive and immutable. No existing column is dropped or repurposed.
--   * location_type is the physical storage geometry (SELECTIVE | PENETRABLE |
--     FLOOR), independent from zone_type (environmental/operational condition).
--     It is backfilled here by the default rule: storage rack positions
--     (non-operational zones) → SELECTIVE, operational areas → FLOOR.
--   * locations.warehouse_id stays NULLABLE during the backfill window; the
--     NOT NULL hardening is V6, after V5's per-tenant backfill is verified.
--   * inventory_items.id / hu_id / lot_id are NULLABLE during the backfill;
--     the business-PK swap (lpn → id) and FK hardening happen in Fase 2 / V6.
--   * Isolation: tenant_id on every new table + indexes (schema fail-closed
--     isolation stays the primary mechanism; tenant_id enables reporting).
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Warehouse aggregate
-- -----------------------------------------------------------------------------
CREATE TABLE warehouses (
    warehouse_id       UUID            NOT NULL PRIMARY KEY,
    code               VARCHAR(100)    NOT NULL,
    name               VARCHAR(255)    NOT NULL,
    tenant_id          VARCHAR(255)    NOT NULL,
    active             BOOLEAN         NOT NULL DEFAULT TRUE,
    version            BIGINT          NOT NULL DEFAULT 0,
    created_date       TIMESTAMP       NOT NULL DEFAULT now(),
    last_modified_date TIMESTAMP,
    created_by         VARCHAR(255),
    last_modified_by   VARCHAR(255),
    CONSTRAINT uk_warehouse_code_tenant UNIQUE (code, tenant_id),
    CONSTRAINT ck_warehouses_code CHECK (length(trim(code)) > 0)
);

CREATE INDEX idx_warehouses_tenant ON warehouses (tenant_id);

-- -----------------------------------------------------------------------------
-- 2. Handling Unit table (schema only; aggregate in Fase 2)
-- -----------------------------------------------------------------------------
CREATE TABLE handling_units (
    hu_id                UUID         NOT NULL PRIMARY KEY,
    lpn                  VARCHAR(50)  NOT NULL,
    warehouse_id         UUID         NOT NULL REFERENCES warehouses (warehouse_id),
    current_location_code VARCHAR(255) REFERENCES locations (location_code),
    status               VARCHAR(20)  NOT NULL CHECK (status IN ('RECEIVING','STORED','PICKING','DISPATCHED','BLOCKED')),
    tenant_id            VARCHAR(255) NOT NULL,
    version              BIGINT       NOT NULL DEFAULT 0,
    created_date         TIMESTAMP    NOT NULL DEFAULT now(),
    last_modified_date   TIMESTAMP,
    created_by           VARCHAR(255),
    last_modified_by     VARCHAR(255),
    CONSTRAINT uk_handling_units_lpn_tenant UNIQUE (lpn, tenant_id)
);

CREATE INDEX idx_handling_units_tenant   ON handling_units (tenant_id);
CREATE INDEX idx_handling_units_warehouse ON handling_units (warehouse_id);
CREATE INDEX idx_handling_units_location ON handling_units (current_location_code);

-- -----------------------------------------------------------------------------
-- 3. locations: physical type, warehouse ownership, deterministic address
-- -----------------------------------------------------------------------------
ALTER TABLE locations ADD COLUMN location_type VARCHAR(20)
    NOT NULL DEFAULT 'SELECTIVE'
    CHECK (location_type IN ('SELECTIVE','PENETRABLE','FLOOR'));

-- Default rule (D6): operational zones are FLOOR areas; every other zone is a
-- rack position → SELECTIVE. Mirrors Location.isOperational().
UPDATE locations SET location_type = 'FLOOR'
WHERE zone_type IN ('RECEIVING_AREA','PICKING_AREA','DISPATCH_AREA','DOCK_DOOR','YARD');

ALTER TABLE locations ADD COLUMN warehouse_id UUID REFERENCES warehouses (warehouse_id);

-- Deterministic physical address ({warehouseCode}-{aisle}-{column}-{level}),
-- stored when the location is assigned to a warehouse (V5 backfill).
ALTER TABLE locations ADD COLUMN physical_address VARCHAR(255);

-- -----------------------------------------------------------------------------
-- 4. inventory_items: identity and canonical-chain foreign keys (nullable
--    during the backfill window; hardened in V6 after clean reconciliation)
-- -----------------------------------------------------------------------------
ALTER TABLE inventory_items ADD COLUMN id UUID;
ALTER TABLE inventory_items ADD COLUMN hu_id UUID REFERENCES handling_units (hu_id);
ALTER TABLE inventory_items ADD COLUMN lot_id VARCHAR(50) REFERENCES inventory_lots (lot_number);

CREATE UNIQUE INDEX uk_inventory_items_id ON inventory_items (id);
CREATE INDEX idx_inventory_items_tenant ON inventory_items (tenant_id);
CREATE INDEX idx_inventory_items_hu     ON inventory_items (hu_id);
CREATE INDEX idx_inventory_items_lot    ON inventory_items (lot_id);
