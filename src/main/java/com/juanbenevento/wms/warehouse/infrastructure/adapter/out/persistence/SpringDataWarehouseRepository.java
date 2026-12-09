package com.juanbenevento.wms.warehouse.infrastructure.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repositorio Spring Data del agregado Warehouse. Toda consulta está
 * acotada por tenant_id (S15): el puerto nunca expone lecturas sin tenant.
 */
public interface SpringDataWarehouseRepository extends JpaRepository<WarehouseEntity, UUID> {

    Optional<WarehouseEntity> findByIdAndTenantId(UUID id, String tenantId);

    Optional<WarehouseEntity> findByTenantIdAndCode(String tenantId, String code);

    List<WarehouseEntity> findByTenantId(String tenantId);
}
