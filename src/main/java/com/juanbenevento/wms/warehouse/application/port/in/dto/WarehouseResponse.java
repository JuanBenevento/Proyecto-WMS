package com.juanbenevento.wms.warehouse.application.port.in.dto;

import java.util.UUID;

public record WarehouseResponse(
        UUID warehouseId,
        String code,
        String name,
        String tenantId,
        boolean active
) {}
