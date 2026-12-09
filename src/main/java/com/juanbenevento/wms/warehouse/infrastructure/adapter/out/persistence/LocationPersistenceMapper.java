package com.juanbenevento.wms.warehouse.infrastructure.adapter.out.persistence;

import com.juanbenevento.wms.inventory.domain.model.InventoryItem;
import com.juanbenevento.wms.warehouse.domain.model.Location;
import com.juanbenevento.wms.warehouse.domain.model.LocationType;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Component
public class LocationPersistenceMapper {
    public LocationEntity toLocationEntity(Location domain) {
        if (domain == null) return null;

        return LocationEntity.builder()
                .locationCode(domain.getLocationCode())
                .aisle(domain.getAisle())
                .column_name(domain.getColumn())
                .level_name(domain.getLevel())
                .zoneType(domain.getZoneType())
                .locationType(domain.getLocationType() != null
                        ? domain.getLocationType()
                        : Location.deriveLocationType(domain.getZoneType(), domain.getAisle()))
                .warehouseId(domain.getWarehouseId())
                .physicalAddress(domain.getPhysicalAddress())
                .maxWeight(domain.getMaxWeight())
                .maxVolume(domain.getMaxVolume())
                .currentWeight(domain.getCurrentWeight())
                .currentVolume(domain.getCurrentVolume())
                .version(domain.getVersion())
                .build();
    }

    public Location toLocationDomain(LocationEntity entity, List<InventoryItem> items) {
        if (entity == null) return null;

        String aisle = entity.getAisle();
        String col = entity.getColumn_name();
        String lvl = entity.getLevel_name();

        if (aisle == null && entity.getLocationCode().contains("-")) {
            String[] parts = entity.getLocationCode().split("-");
            if (parts.length >= 3) {
                aisle = parts[0];
                col = parts[1];
                lvl = parts[2];
            }
        }

        return Location.fromRepository(
                entity.getLocationCode(),
                aisle,
                col,
                lvl,
                entity.getZoneType(),
                entity.getLocationType() != null
                        ? entity.getLocationType()
                        : Location.deriveLocationType(entity.getZoneType(), aisle),
                entity.getWarehouseId(),
                entity.getPhysicalAddress(),
                entity.getMaxWeight(),
                entity.getMaxVolume(),
                items,
                // D4 (S13): conservar la ocupación persistida; NO recalcular
                // desde items hidratados (pueden venir sin Product).
                entity.getCurrentWeight(),
                entity.getCurrentVolume(),
                entity.getVersion()
        );
    }

    public Location toLocationDomain(LocationEntity entity) {
        return toLocationDomain(entity, Collections.emptyList());
    }
}
