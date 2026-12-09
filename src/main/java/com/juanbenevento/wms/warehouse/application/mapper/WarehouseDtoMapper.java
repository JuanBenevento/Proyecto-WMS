package com.juanbenevento.wms.warehouse.application.mapper;

import com.juanbenevento.wms.warehouse.application.port.in.dto.WarehouseResponse;
import com.juanbenevento.wms.warehouse.domain.model.Warehouse;
import org.springframework.stereotype.Component;

@Component
public class WarehouseDtoMapper {

    public WarehouseResponse toResponse(Warehouse warehouse) {
        if (warehouse == null) return null;

        return new WarehouseResponse(
                warehouse.getId(),
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.getTenantId(),
                warehouse.isActive()
        );
    }
}
