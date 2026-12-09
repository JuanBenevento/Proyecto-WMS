package com.juanbenevento.wms.inventory.infrastructure.out.persistence;

import com.juanbenevento.wms.inventory.application.port.out.MaterialProfileRepositoryPort;
import com.juanbenevento.wms.inventory.domain.model.MaterialProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Adaptador JPA del puerto {@link MaterialProfileRepositoryPort}.
 */
@Component
@RequiredArgsConstructor
public class MaterialProfileJpaAdapter implements MaterialProfileRepositoryPort {

    private final MaterialProfileJpaRepository jpaRepository;

    @Override
    public MaterialProfile save(MaterialProfile profile) {
        MaterialProfileEntity entity = MaterialProfileEntity.from(profile);
        MaterialProfileEntity saved = jpaRepository.save(entity);
        return saved.toDomain();
    }

    @Override
    public Optional<MaterialProfile> findBySku(String sku) {
        return jpaRepository.findByProductSku(sku).map(MaterialProfileEntity::toDomain);
    }
}
