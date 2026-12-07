package com.juanbenevento.wms.warehouse.application.port.in.command;

import jakarta.validation.constraints.NotBlank;

/**
 * Comando de creación de un depósito (agregado Warehouse) para el tenant
 * actual. El tenantId no viaja en el comando: se toma del contexto de
 * seguridad (fail-closed).
 */
public record CreateWarehouseCommand(
        @NotBlank String code,
        @NotBlank String name
) {
    public CreateWarehouseCommand {
        if (code == null || code.isBlank()) throw new IllegalArgumentException("Código requerido");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Nombre requerido");
    }
}
