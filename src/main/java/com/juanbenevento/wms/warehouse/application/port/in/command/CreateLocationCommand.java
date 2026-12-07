package com.juanbenevento.wms.warehouse.application.port.in.command;

import com.juanbenevento.wms.warehouse.domain.model.ZoneType;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateLocationCommand(
        String locationCode,
        ZoneType zoneType,
        BigDecimal maxWeight,
        BigDecimal maxVolume,
        UUID warehouseId
) {
    public CreateLocationCommand {
        if (locationCode == null || locationCode.isBlank()) throw new IllegalArgumentException("Código requerido");
        if (maxWeight.compareTo(BigDecimal.ZERO) <= 0) throw new IllegalArgumentException("Peso máximo inválido");
    }

    /**
     * Constructor de compatibilidad: ubicación sin warehouse asociado
     * (los campos warehouseId/dirección son aditivos y opcionales).
     */
    public CreateLocationCommand(String locationCode, ZoneType zoneType,
                                 BigDecimal maxWeight, BigDecimal maxVolume) {
        this(locationCode, zoneType, maxWeight, maxVolume, null);
    }
}
