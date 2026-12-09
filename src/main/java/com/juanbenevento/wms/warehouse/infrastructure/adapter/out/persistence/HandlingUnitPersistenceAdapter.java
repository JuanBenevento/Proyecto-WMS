package com.juanbenevento.wms.warehouse.infrastructure.adapter.out.persistence;

import com.juanbenevento.wms.inventory.infrastructure.out.persistence.SpringDataInventoryRepository;
import com.juanbenevento.wms.warehouse.application.port.out.HandlingUnitRepositoryPort;
import com.juanbenevento.wms.warehouse.application.port.out.HUOccupancy;
import com.juanbenevento.wms.warehouse.domain.model.HandlingUnit;
import com.juanbenevento.wms.warehouse.domain.model.HUContentLine;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de persistencia del agregado HandlingUnit (Fase 2).
 *
 * <p>El contenido de la HU se deriva del stock ligado por FK
 * ({@code inventory_items.hu_id}) y su ocupación (peso/volumen) se calcula
 * desde ese stock real (misma fórmula que el recálculo de V5), para poder
 * aplicar deltas de capacidad en el movimiento (D4/S13).
 */
@Component
@RequiredArgsConstructor
public class HandlingUnitPersistenceAdapter implements HandlingUnitRepositoryPort {

    private final SpringDataHandlingUnitRepository springRepository;
    private final SpringDataInventoryRepository inventoryRepository;
    private final HandlingUnitPersistenceMapper mapper;

    @Override
    public HandlingUnit save(HandlingUnit handlingUnit) {
        HandlingUnitEntity saved = springRepository.save(mapper.toEntity(handlingUnit));
        return mapper.toDomain(saved, getContent(saved.getId()));
    }

    @Override
    public Optional<HandlingUnit> findByLpn(String lpn, String tenantId) {
        return springRepository.findByTenantIdAndLpn(tenantId, lpn)
                .map(entity -> mapper.toDomain(entity, getContent(entity.getId())));
    }

    @Override
    public List<HandlingUnit> findAll(String tenantId) {
        return springRepository.findByTenantId(tenantId).stream()
                .map(entity -> mapper.toDomain(entity, getContent(entity.getId())))
                .toList();
    }

    @Override
    public List<HandlingUnit> findAllByWarehouse(UUID warehouseId, String tenantId) {
        return springRepository.findByTenantIdAndWarehouseId(tenantId, warehouseId).stream()
                .map(entity -> mapper.toDomain(entity, getContent(entity.getId())))
                .toList();
    }

    @Override
    public List<HUContentLine> getContent(UUID huId) {
        return inventoryRepository.findByHuId(huId).stream()
                .map(item -> new HUContentLine(
                        item.getProductSku(),
                        item.getLotId(),
                        item.getQuantity() != null ? item.getQuantity() : BigDecimal.ZERO))
                .toList();
    }

    @Override
    public HUOccupancy getOccupancy(UUID huId) {
        List<Object[]> rows = inventoryRepository.sumOccupancyByHuId(huId);

        if (rows.isEmpty()) {
            return HUOccupancy.zero();
        }
        Object[] row = rows.get(0);
        return new HUOccupancy(toBigDecimal(row[0]), toBigDecimal(row[1]));
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal bd ? bd : new BigDecimal(value.toString());
    }
}
