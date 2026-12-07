package com.juanbenevento.wms.warehouse.infrastructure.adapter.out.persistence;

import com.juanbenevento.wms.shared.infrastructure.adapter.out.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.util.UUID;

/**
 * Entidad JPA del agregado Warehouse (tabla warehouses, migración V4).
 *
 * <p>Hereda de {@link AuditableEntity}: tenant_id (compatibilidad migración),
 * version (optimistic locking) y columnas de auditoría.
 */
@Entity
@Table(name = "warehouses")
@Getter
@Setter
@SuperBuilder
@AllArgsConstructor
@NoArgsConstructor
public class WarehouseEntity extends AuditableEntity {

    @Id
    @Column(name = "warehouse_id")
    private UUID id;

    @Column(nullable = false, length = 100)
    private String code;

    @Column(nullable = false)
    private String name;

    @Builder.Default
    @Column(nullable = false)
    private Boolean active = true;
}
