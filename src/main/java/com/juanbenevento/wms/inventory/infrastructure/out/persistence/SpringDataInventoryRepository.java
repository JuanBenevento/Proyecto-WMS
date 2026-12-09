package com.juanbenevento.wms.inventory.infrastructure.out.persistence;

import com.juanbenevento.wms.inventory.domain.model.InventoryStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.util.List;


import java.util.UUID;

public interface SpringDataInventoryRepository extends JpaRepository<InventoryItemEntity, String> {
    List<InventoryItemEntity> findByProductSku(String productSku);
    List<InventoryItemEntity> findByLocationCode(String locationCode);
    List<InventoryItemEntity> findByProductSkuAndStatusOrderByExpiryDateAsc(String productSku, InventoryStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000")})
    @Query("SELECT i " +
            "FROM InventoryItemEntity i " +
            "WHERE i.productSku = :sku " +
            "AND i.status = :status " +
            "ORDER BY i.expiryDate ASC")
    List<InventoryItemEntity> findAndLockByProductSku(@Param("sku") String sku, @Param("status") InventoryStatus status);

    /**
     * warehouse-hu-location (Fase 2, S3): contenido de una HU — stock ligado
     * por la FK hu_id.
     */
    List<InventoryItemEntity> findByHuId(UUID huId);

    /**
     * D4 (S13): ocupación (peso, volumen) de una HU calculada desde su stock
     * real (join con products), misma fórmula que el recálculo de V5.
     */
    @Query("SELECT COALESCE(SUM(i.quantity * p.weight), 0), " +
            "COALESCE(SUM(i.quantity * p.width * p.height * p.depth), 0) " +
            "FROM InventoryItemEntity i JOIN ProductEntity p ON p.sku = i.productSku " +
            "WHERE i.huId = :huId")
    List<Object[]> sumOccupancyByHuId(@Param("huId") UUID huId);
}
