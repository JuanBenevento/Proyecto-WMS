package com.juanbenevento.wms.warehouse.infrastructure.adapter.out.persistence;

import com.juanbenevento.wms.shared.infrastructure.adapter.out.persistence.AuditableEntity;
import com.juanbenevento.wms.warehouse.domain.model.HUStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.util.UUID;

/**
 * Entidad JPA del agregado HandlingUnit (tabla handling_units, migración V4).
 *
 * <p>Hereda de {@link AuditableEntity}: tenant_id, version (optimistic
 * locking, serializa movimientos concurrentes — D4) y auditoría. El contenido
 * NO se guarda aquí: se deriva del stock ligado por FK
 * (inventory_items.hu_id — cadena canónica Material → Lot → HU → Location).
 */
@Entity
@Table(name = "handling_units")
@Getter
@Setter
@SuperBuilder
@AllArgsConstructor
@NoArgsConstructor
public class HandlingUnitEntity extends AuditableEntity {

    @Id
    @Column(name = "hu_id")
    private UUID id;

    @Column(nullable = false, length = 50)
    private String lpn;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    /**
     * S3 — Ubicación física actual de la HU; solo es NULL mientras la HU está
     * en RECEIVING/DISPATCHING.
     */
    @Column(name = "current_location_code")
    private String currentLocationCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HUStatus status;
}
