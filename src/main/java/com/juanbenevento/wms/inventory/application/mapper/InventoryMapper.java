package com.juanbenevento.wms.inventory.application.mapper;

import com.juanbenevento.wms.inventory.application.port.in.dto.InventoryItemResponse;
import com.juanbenevento.wms.inventory.domain.model.InventoryItem;
import com.juanbenevento.wms.inventory.infrastructure.out.persistence.InventoryItemEntity;
import com.juanbenevento.wms.shared.domain.valueobject.BatchNumber;
import com.juanbenevento.wms.shared.domain.valueobject.Lpn;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class InventoryMapper {

    // Domain -> DTO (Response)
    public InventoryItemResponse toItemResponse(InventoryItem item) {
        if (item == null) return null;
        return new InventoryItemResponse(
                item.getLpn().getValue(),  // Lpn -> String
                item.getProductSku(),
                (item.getProduct() != null) ? item.getProduct().getName() : "Desconocido",
                item.getQuantity(),
                (item.getStatus() != null) ? item.getStatus().name() : "N/A",
                item.getBatchNumber().getValue(),  // BatchNumber -> String
                item.getExpiryDate(),
                item.getLocationCode()
        );
    }

    // Domain -> Entity (DB)
    public InventoryItemEntity toItemEntity(InventoryItem domain) {
        if (domain == null) return null;
        return InventoryItemEntity.builder()
                // JPA excluye @Convert sobre @Id: la conversión Lpn ↔ String
                // vive aquí (mismo criterio que LotEntity con batch_number).
                .lpn(domain.getLpn() != null ? domain.getLpn().getValue() : null)
                .batchNumber(domain.getBatchNumber() != null ? domain.getBatchNumber().getValue() : null)
                .productSku(domain.getProductSku())
                .quantity(domain.getQuantity())
                .expiryDate(domain.getExpiryDate())
                .status(domain.getStatus())
                .locationCode(domain.getLocationCode())
                .version(domain.getVersion())
                // warehouse-hu-location (Fase 2, S3): identidad técnica única
                // y FKs a HU/lote; V6 endurece id a NOT NULL.
                .id(domain.getId() != null ? domain.getId() : UUID.randomUUID())
                .huId(domain.getHuId())
                .lotId(domain.getLotId())
                .build();
    }

    // Entity -> Domain (reconstrucción sin Product)
    public InventoryItem toItemDomain(InventoryItemEntity entity) {
        if (entity == null) return null;
        return InventoryItem.fromRepository(
                entity.getLpn() != null ? Lpn.fromRaw(entity.getLpn()) : null,
                entity.getProductSku(),
                entity.getQuantity(),
                entity.getBatchNumber() != null ? BatchNumber.fromRaw(entity.getBatchNumber()) : null,
                entity.getExpiryDate(),
                entity.getStatus(),
                entity.getLocationCode(),
                entity.getVersion(),
                entity.getId(),
                entity.getHuId(),
                entity.getLotId()
        );
    }
}
