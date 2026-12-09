package com.juanbenevento.wms.warehouse.application.port.in.command;

import jakarta.validation.constraints.NotBlank;

/**
 * S10 — Movimiento de la HU completa: el contenido/stock no cambia, solo la
 * ubicación actual (y la capacidad de origen/destino en la misma transacción).
 */
public record MoveHandlingUnitCommand(
        String lpn,
        @NotBlank String targetLocationCode
) {
    public MoveHandlingUnitCommand {
        if (lpn == null || lpn.isBlank()) {
            throw new IllegalArgumentException("El LPN de la unidad de manejo es obligatorio");
        }
        if (targetLocationCode == null || targetLocationCode.isBlank()) {
            throw new IllegalArgumentException("La ubicación destino es obligatoria");
        }
    }
}
