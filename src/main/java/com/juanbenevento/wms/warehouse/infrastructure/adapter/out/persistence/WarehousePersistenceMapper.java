package com.juanbenevento.wms.warehouse.infrastructure.adapter.out.persistence;

import com.juanbenevento.wms.warehouse.domain.model.Warehouse;
import org.springframework.stereotype.Component;

@Component
public class WarehousePersistenceMapper {

    public WarehouseEntity toWarehouseEntity(Warehouse domain) {
        if (domain == null) return null;

        WarehouseEntity entity = WarehouseEntity.builder()
                .id(domain.getId())
                .code(domain.getCode())
                .name(domain.getName())
                .active(domain.isActive())
                .build();
        entity.setTenantId(domain.getTenantId());
        return entity;
    }

    public Warehouse toWarehouseDomain(WarehouseEntity entity) {
        if (entity == null) return null;

        return Warehouse.fromRepository(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getTenantId(),
                Boolean.TRUE.equals(entity.getActive())
        );
    }
}
