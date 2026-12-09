package com.juanbenevento.wms.inventory.application.port.out;

import com.juanbenevento.wms.inventory.domain.model.MaterialProfile;

import java.util.Optional;

/**
 * Puerto de persistencia de perfiles de material (Fase 3, S6).
 */
public interface MaterialProfileRepositoryPort {

    MaterialProfile save(MaterialProfile profile);

    Optional<MaterialProfile> findBySku(String sku);
}
