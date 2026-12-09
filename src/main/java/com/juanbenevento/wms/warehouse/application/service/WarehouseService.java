package com.juanbenevento.wms.warehouse.application.service;

import com.juanbenevento.wms.shared.infrastructure.tenant.TenantContext;
import com.juanbenevento.wms.warehouse.application.mapper.WarehouseDtoMapper;
import com.juanbenevento.wms.warehouse.application.port.in.command.CreateWarehouseCommand;
import com.juanbenevento.wms.warehouse.application.port.in.dto.WarehouseResponse;
import com.juanbenevento.wms.warehouse.application.port.in.usecases.ManageWarehouseUseCase;
import com.juanbenevento.wms.warehouse.application.port.out.WarehouseRepositoryPort;
import com.juanbenevento.wms.warehouse.domain.exception.WarehouseAlreadyExistsException;
import com.juanbenevento.wms.warehouse.domain.exception.WarehouseNotFoundException;
import com.juanbenevento.wms.warehouse.domain.model.Warehouse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Casos de uso del agregado Warehouse, aislados por tenant (S15).
 *
 * <p>El tenant se toma SIEMPRE del contexto de seguridad (ThreadLocal), nunca
 * de la petición. Sin contexto de tenant las operaciones fallan cerradas.
 */
@Service
@RequiredArgsConstructor
public class WarehouseService implements ManageWarehouseUseCase {

    private final WarehouseRepositoryPort warehouseRepository;
    private final WarehouseDtoMapper mapper;

    @Override
    @Transactional
    public WarehouseResponse createWarehouse(CreateWarehouseCommand command) {
        String tenantId = requireTenant();

        if (warehouseRepository.findByCode(command.code(), tenantId).isPresent()) {
            throw new WarehouseAlreadyExistsException(command.code());
        }

        Warehouse newWarehouse = Warehouse.create(command.code(), command.name(), tenantId);

        return mapper.toResponse(warehouseRepository.save(newWarehouse));
    }

    @Override
    @Transactional(readOnly = true)
    public WarehouseResponse getWarehouse(UUID warehouseId) {
        String tenantId = requireTenant();

        Warehouse warehouse = warehouseRepository.findById(warehouseId, tenantId)
                .orElseThrow(() -> new WarehouseNotFoundException(warehouseId));

        return mapper.toResponse(warehouse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WarehouseResponse> getAllWarehouses() {
        String tenantId = requireTenant();

        return warehouseRepository.findAll(tenantId).stream()
                .map(mapper::toResponse)
                .toList();
    }

    private String requireTenant() {
        String tenantId = TenantContext.getTenantId();

        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalStateException("Operación no permitida: Falta contexto de Tenant.");
        }
        return tenantId;
    }
}
