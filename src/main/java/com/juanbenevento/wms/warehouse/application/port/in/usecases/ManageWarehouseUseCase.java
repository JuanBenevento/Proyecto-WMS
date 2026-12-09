package com.juanbenevento.wms.warehouse.application.port.in.usecases;

import com.juanbenevento.wms.warehouse.application.port.in.command.CreateWarehouseCommand;
import com.juanbenevento.wms.warehouse.application.port.in.dto.WarehouseResponse;

import java.util.List;
import java.util.UUID;

/**
 * Casos de uso del agregado Warehouse, siempre acotados al tenant del
 * contexto actual (fail-closed).
 */
public interface ManageWarehouseUseCase {

    WarehouseResponse createWarehouse(CreateWarehouseCommand command);

    WarehouseResponse getWarehouse(UUID warehouseId);

    List<WarehouseResponse> getAllWarehouses();
}
