package com.juanbenevento.wms.warehouse.application.port.in.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * S3/S10 — Vista del agregado HandlingUnit: LPN, ubicación actual (dueña de
 * la HU) y contenido homogéneo con su trazabilidad material/lote.
 */
public record HandlingUnitResponse(
        UUID huId,
        String lpn,
        UUID warehouseId,
        String currentLocationCode,
        String status,
        String tenantId,
        Long version,
        List<HUContentLineResponse> content
) {
    public record HUContentLineResponse(
            String productSku,
            String lotId,
            BigDecimal quantity
    ) {}
}
