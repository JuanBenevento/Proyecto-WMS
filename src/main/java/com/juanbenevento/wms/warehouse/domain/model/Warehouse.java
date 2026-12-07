package com.juanbenevento.wms.warehouse.domain.model;

import lombok.Getter;

import java.util.UUID;

/**
 * Agregado raíz {@code Warehouse} (feature warehouse-hu-location, Fase 1).
 *
 * <p>Un tenant puede tener más de un depósito. Toda {@link Location} pertenece
 * a exactamente un warehouse; el código es único por tenant.
 */
@Getter
public class Warehouse {
    private final UUID id;
    private final String code;
    private final String name;
    private final String tenantId;
    private final boolean active;

    private Warehouse(UUID id, String code, String name, String tenantId, boolean active) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.tenantId = tenantId;
        this.active = active;
    }

    // --- FACTORY METHODS (DDD) ---

    public static Warehouse create(String code, String name, String tenantId) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("El código del depósito es requerido");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre del depósito es requerido");
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("El tenant del depósito es requerido");
        }
        return new Warehouse(UUID.randomUUID(), code.trim(), name.trim(), tenantId.trim(), true);
    }

    public static Warehouse fromRepository(UUID id, String code, String name,
                                           String tenantId, boolean active) {
        return new Warehouse(id, code, name, tenantId, active);
    }
}
