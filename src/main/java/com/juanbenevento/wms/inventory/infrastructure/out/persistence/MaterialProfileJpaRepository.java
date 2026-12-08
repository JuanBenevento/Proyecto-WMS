package com.juanbenevento.wms.inventory.infrastructure.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio Spring Data para {@link MaterialProfileEntity}.
 */
@Repository
public interface MaterialProfileJpaRepository extends JpaRepository<MaterialProfileEntity, String> {

    Optional<MaterialProfileEntity> findByProductSku(String productSku);
}
