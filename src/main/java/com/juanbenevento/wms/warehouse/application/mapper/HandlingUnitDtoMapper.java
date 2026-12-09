package com.juanbenevento.wms.warehouse.application.mapper;

import com.juanbenevento.wms.warehouse.application.port.in.dto.HandlingUnitResponse;
import com.juanbenevento.wms.warehouse.domain.model.HandlingUnit;
import org.springframework.stereotype.Component;

@Component
public class HandlingUnitDtoMapper {

    public HandlingUnitResponse toResponse(HandlingUnit unit) {
        if (unit == null) return null;

        return new HandlingUnitResponse(
                unit.getHuId(),
                unit.getLpn(),
                unit.getWarehouseId(),
                unit.getCurrentLocationCode(),
                unit.getStatus() != null ? unit.getStatus().name() : null,
                unit.getTenantId(),
                unit.getVersion(),
                unit.getContent().stream()
                        .map(line -> new HandlingUnitResponse.HUContentLineResponse(
                                line.getProductSku(),
                                line.getLotId(),
                                line.getQuantity()))
                        .toList()
        );
    }
}
