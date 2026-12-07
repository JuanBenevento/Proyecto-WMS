package com.juanbenevento.wms.warehouse.application.service;

import com.juanbenevento.wms.inventory.application.port.out.MovementRepository;
import com.juanbenevento.wms.inventory.domain.model.InventoryMovement;
import com.juanbenevento.wms.shared.domain.exception.DomainException;
import com.juanbenevento.wms.shared.infrastructure.tenant.TenantContext;
import com.juanbenevento.wms.shared.domain.valueobject.WmsConstants;
import com.juanbenevento.wms.warehouse.application.mapper.HandlingUnitDtoMapper;
import com.juanbenevento.wms.warehouse.application.port.in.command.MoveHandlingUnitCommand;
import com.juanbenevento.wms.warehouse.application.port.in.dto.HandlingUnitResponse;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageHandlingUnitUseCase;
import com.juanbenevento.wms.warehouse.application.port.out.HandlingUnitRepositoryPort;
import com.juanbenevento.wms.warehouse.application.port.out.HUOccupancy;
import com.juanbenevento.wms.warehouse.application.port.out.LocationRepositoryPort;
import com.juanbenevento.wms.warehouse.domain.exception.HandlingUnitNotFoundException;
import com.juanbenevento.wms.warehouse.domain.exception.LocationNotFoundException;
import com.juanbenevento.wms.warehouse.domain.model.HandlingUnit;
import com.juanbenevento.wms.warehouse.domain.model.HUContentLine;
import com.juanbenevento.wms.warehouse.domain.model.Location;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Casos de uso del agregado HandlingUnit, aislados por tenant (S15) y con la
 * capacidad actualizada como deltas dentro de la misma transacción (D4/S13).
 */
@Service
@RequiredArgsConstructor
public class HandlingUnitService implements ManageHandlingUnitUseCase {

    private final HandlingUnitRepositoryPort handlingUnitRepository;
    private final LocationRepositoryPort locationRepository;
    private final MovementRepository movementRepository;
    private final HandlingUnitDtoMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public List<HandlingUnitResponse> getHandlingUnits(UUID warehouseId) {
        String tenantId = requireTenant();

        List<HandlingUnit> units = (warehouseId != null)
                ? handlingUnitRepository.findAllByWarehouse(warehouseId, tenantId)
                : handlingUnitRepository.findAll(tenantId);

        return units.stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public HandlingUnitResponse getHandlingUnit(String lpn) {
        String tenantId = requireTenant();

        return handlingUnitRepository.findByLpn(lpn, tenantId)
                .map(mapper::toResponse)
                .orElseThrow(() -> new HandlingUnitNotFoundException(lpn));
    }

    /**
     * S10/S13 — Mueve la HU completa: el stock y el contenido no cambian,
     * únicamente la ubicación actual; el origen se libera y el destino se
     * carga con deltas en esta misma transacción, serializada por el versionado
     * optimista de locations/handling_units. La trazabilidad material/lote
     * reside en el contenido de la HU y queda registrado un movimiento de
     * reubicación por línea de contenido.
     */
    @Override
    @Transactional
    public HandlingUnitResponse move(MoveHandlingUnitCommand command) {
        String tenantId = requireTenant();

        HandlingUnit handlingUnit = handlingUnitRepository.findByLpn(command.lpn(), tenantId)
                .orElseThrow(() -> new HandlingUnitNotFoundException(command.lpn()));

        String originCode = handlingUnit.getCurrentLocationCode();
        String targetCode = command.targetLocationCode().trim();

        if (targetCode.equals(originCode)) {
            throw new DomainException("La unidad de manejo " + handlingUnit.getLpn()
                    + " ya se encuentra en la ubicación " + targetCode);
        }

        Location origin = locationRepository.findByCode(originCode)
                .orElseThrow(() -> new LocationNotFoundException(originCode));
        Location destination = locationRepository.findByCode(targetCode)
                .orElseThrow(() -> new LocationNotFoundException(targetCode));

        HUOccupancy occupancy = handlingUnitRepository.getOccupancy(handlingUnit.getHuId());

        origin.removeOccupancyDelta(occupancy.weight(), occupancy.volume());
        destination.applyOccupancyDelta(occupancy.weight(), occupancy.volume());

        handlingUnit.moveToLocation(targetCode);

        locationRepository.save(origin);
        locationRepository.save(destination);
        HandlingUnit saved = handlingUnitRepository.save(handlingUnit);

        recordRelocationMovements(handlingUnitRepository.getContent(handlingUnit.getHuId()),
                originCode, targetCode);

        return mapper.toResponse(saved);
    }

    private void recordRelocationMovements(List<HUContentLine> content,
                                           String originCode, String targetCode) {
        String performedBy = getCurrentUser();

        for (HUContentLine line : content) {
            movementRepository.save(InventoryMovement.transfer(
                    line.getLotId() != null ? line.getLotId() : line.getProductSku(),
                    line.getQuantity(),
                    originCode,
                    targetCode,
                    performedBy
            ));
        }
    }

    private String requireTenant() {
        String tenantId = TenantContext.getTenantId();

        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalStateException("Operación no permitida: Falta contexto de Tenant.");
        }
        return tenantId;
    }

    private String getCurrentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : WmsConstants.SYSTEM_USER;
    }
}
