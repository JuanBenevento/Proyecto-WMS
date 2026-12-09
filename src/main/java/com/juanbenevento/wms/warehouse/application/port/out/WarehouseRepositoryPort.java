package com.juanbenevento.wms.warehouse.application.port.out;

import com.juanbenevento.wms.warehouse.domain.model.Warehouse;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto de salida del agregado Warehouse. Toda operación recibe el tenantId
 * explícito: el aislamiento por tenant nunca se delega al adaptador.
 */
public interface WarehouseRepositoryPort {

    Warehouse save(Warehouse warehouse);

    Optional<Warehouse> findById(UUID warehouseId, String tenantId);

    Optional<Warehouse> findByCode(String code, String tenantId);

    List<Warehouse> findAll(String tenantId);
}
