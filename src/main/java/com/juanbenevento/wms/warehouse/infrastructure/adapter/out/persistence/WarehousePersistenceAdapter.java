package com.juanbenevento.wms.warehouse.infrastructure.adapter.out.persistence;

import com.juanbenevento.wms.warehouse.application.port.out.WarehouseRepositoryPort;
import com.juanbenevento.wms.warehouse.domain.model.Warehouse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class WarehousePersistenceAdapter implements WarehouseRepositoryPort {

    private final SpringDataWarehouseRepository springRepository;
    private final WarehousePersistenceMapper mapper;

    @Override
    public Warehouse save(Warehouse warehouse) {
        WarehouseEntity entity = mapper.toWarehouseEntity(warehouse);
        WarehouseEntity saved = springRepository.save(entity);
        return mapper.toWarehouseDomain(saved);
    }

    @Override
    public Optional<Warehouse> findById(UUID warehouseId, String tenantId) {
        return springRepository.findByIdAndTenantId(warehouseId, tenantId)
                .map(mapper::toWarehouseDomain);
    }

    @Override
    public Optional<Warehouse> findByCode(String code, String tenantId) {
        return springRepository.findByTenantIdAndCode(tenantId, code)
                .map(mapper::toWarehouseDomain);
    }

    @Override
    public List<Warehouse> findAll(String tenantId) {
        return springRepository.findByTenantId(tenantId).stream()
                .map(mapper::toWarehouseDomain)
                .toList();
    }
}
