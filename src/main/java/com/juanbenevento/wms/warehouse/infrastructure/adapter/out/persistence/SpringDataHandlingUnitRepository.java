package com.juanbenevento.wms.warehouse.infrastructure.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * S15 — Todas las consultas quedan acotadas por tenant_id (fail-closed: el
 * LPN solo resuelve dentro del tenant del contexto).
 */
public interface SpringDataHandlingUnitRepository extends JpaRepository<HandlingUnitEntity, UUID> {

    Optional<HandlingUnitEntity> findByTenantIdAndLpn(String tenantId, String lpn);

    List<HandlingUnitEntity> findByTenantId(String tenantId);

    List<HandlingUnitEntity> findByTenantIdAndWarehouseId(String tenantId, UUID warehouseId);
}
