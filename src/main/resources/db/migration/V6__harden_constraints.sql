-- =============================================================================
-- Flyway Migration: V6__harden_constraints.sql
-- =============================================================================
-- Feature warehouse-hu-location (T4, Fase 2) — S8, decisión del diseño (tabla
-- de migraciones): "NOT NULL/FK definitivos sobre hu_id, warehouse_id — solo
-- si V5 no reporta huérfanos".
--
-- Preconditions observed in test conditions:
--   * On a fresh database the V5 backfill runs on empty tables and the
--     exception report warehouse_hu_backfill_exceptions stays EMPTY, so the
--     reconciliation is unambiguous and hardening may proceed.
--   * handling_units rows were created 1:1 from inventory LPNs (V5 step 4),
--     so linking inventory_items.hu_id by (lpn, tenant_id) — UNIQUE per V4 —
--     is unambiguous.
--
-- Deliberately NOT hardened here (deferred to the Phase 3 unified reception,
-- which creates a HU and a lot for every new stock row):
--   * inventory_items.hu_id NOT NULL  — legacy/new receptions do not create
--     HUs yet (Phase 3, D3); forcing NOT NULL now would break them.
--   * inventory_items.lot_id NOT NULL — same reason.
--   * locations.warehouse_id NOT NULL — locations can still be created
--     without a warehouse (optional warehouseId in the API contract).
--
-- Notes:
--   * Additive and immutable; no existing column is dropped or repurposed.
--   * The FKs themselves already exist since V4 (hu_id, lot_id, warehouse_id).
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Unambiguous backfill: every item whose LPN became a HU (V5) links to it
-- -----------------------------------------------------------------------------
UPDATE inventory_items i
SET hu_id = h.hu_id
FROM handling_units h
WHERE h.lpn = i.lpn
  AND h.tenant_id = i.tenant_id
  AND i.hu_id IS NULL;

-- -----------------------------------------------------------------------------
-- 2. inventory_items.id (technical UUID identity): backfill + NOT NULL.
--    Safe for every flow: the application populates id on each insert and
--    uk_inventory_items_id (V4) keeps it unique.
-- -----------------------------------------------------------------------------
UPDATE inventory_items SET id = gen_random_uuid() WHERE id IS NULL;

ALTER TABLE inventory_items ALTER COLUMN id SET NOT NULL;
