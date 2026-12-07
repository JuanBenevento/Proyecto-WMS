package com.juanbenevento.wms.warehouse.infrastructure.adapter.out.persistence;

import com.juanbenevento.wms.warehouse.domain.model.HandlingUnit;
import com.juanbenevento.wms.warehouse.domain.model.HUContentLine;
import com.juanbenevento.wms.warehouse.domain.model.HUStatus;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class HandlingUnitPersistenceMapper {

    public HandlingUnitEntity toEntity(HandlingUnit domain) {
        if (domain == null) return null;

        HandlingUnitEntity entity = HandlingUnitEntity.builder()
                .id(domain.getHuId())
                .lpn(domain.getLpn())
                .warehouseId(domain.getWarehouseId())
                .currentLocationCode(domain.getCurrentLocationCode())
                .status(domain.getStatus())
                // versión no nula → Spring Data hace merge (no persist) sobre
                // la entidad ya gestionada; el versionado optimista se mantiene
                .version(domain.getVersion())
                .build();
        if (domain.getTenantId() != null) {
            entity.setTenantId(domain.getTenantId());
        }
        return entity;
    }

    public HandlingUnit toDomain(HandlingUnitEntity entity, List<HUContentLine> content) {
        if (entity == null) return null;

        return HandlingUnit.fromRepository(
                entity.getId(),
                entity.getLpn(),
                entity.getWarehouseId(),
                entity.getTenantId(),
                entity.getCurrentLocationCode(),
                entity.getStatus() != null ? entity.getStatus() : HUStatus.STORED,
                content,
                entity.getVersion()
        );
    }
}
