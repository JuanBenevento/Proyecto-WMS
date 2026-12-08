package com.juanbenevento.wms.inventory.application.port.in.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import com.juanbenevento.wms.inventory.domain.model.MaterialProfile;

/**
 * Respuesta canonica de recepcion. Ambos endpoints legales deben devolver el
 * mismo modelo (S12).
 */
public record ReceiveMaterialResponse(

        String lotNumber,

        String lpn,

        UUID huId,

        String productSku,

        BigDecimal baseQuantity,

        MaterialProfile.UnitOfMeasure baseUnit,

        String locationCode,

        LocalDateTime receivedAt,

        String receivedBy

) {}
