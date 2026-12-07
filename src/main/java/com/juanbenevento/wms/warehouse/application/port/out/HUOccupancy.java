package com.juanbenevento.wms.warehouse.application.port.out;

import java.math.BigDecimal;

/**
 * D4/S13 — Ocupación física total de una HU (peso y volumen), calculada
 * desde su stock real para aplicar los deltas de capacidad en la misma
 * transacción del movimiento.
 */
public record HUOccupancy(BigDecimal weight, BigDecimal volume) {

    public static HUOccupancy zero() {
        return new HUOccupancy(BigDecimal.ZERO, BigDecimal.ZERO);
    }
}
