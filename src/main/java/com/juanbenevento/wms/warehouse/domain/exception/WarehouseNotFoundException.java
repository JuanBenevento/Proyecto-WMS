package com.juanbenevento.wms.warehouse.domain.exception;

import com.juanbenevento.wms.shared.domain.exception.DomainException;

import java.util.UUID;

/**
 * Excepción lanzada cuando el warehouse no existe para el tenant actual
 * (el aislamiento por tenant es fail-closed: un warehouse de otro tenant
 * "no existe" para quien consulta).
 */
public class WarehouseNotFoundException extends DomainException {

    private final UUID warehouseId;

    public WarehouseNotFoundException(UUID warehouseId) {
        super(String.format("Depósito con id '%s' no encontrado para este tenant", warehouseId));
        this.warehouseId = warehouseId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }
}
