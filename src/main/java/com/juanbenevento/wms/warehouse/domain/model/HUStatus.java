package com.juanbenevento.wms.warehouse.domain.model;

/**
 * Ciclo de vida de una Handling Unit (feature warehouse-hu-location, Fase 2).
 *
 * Coincide con el CHECK de handling_units.status (migración V4):
 * RECEIVING | STORED | PICKING | DISPATCHED | BLOCKED.
 */
public enum HUStatus {
    RECEIVING,
    STORED,
    PICKING,
    DISPATCHED,
    BLOCKED
}
