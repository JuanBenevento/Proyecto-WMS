package com.juanbenevento.wms.inventory.infrastructure.out.persistence;

import com.juanbenevento.wms.inventory.domain.model.InventoryStatus;
import com.juanbenevento.wms.shared.infrastructure.adapter.out.persistence.AuditableEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "inventory_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class InventoryItemEntity extends AuditableEntity {
    
    /**
     * PK técnica durante la ventana de compatibilidad (D1). Se mapea como
     * String: la especificación JPA excluye los atributos @Id de @Convert
     * (Hibernate lo ignora y el binding falla con "Wrap/Unwrap strategy not
     * known for Lpn"); la conversión Lpn ↔ String vive en el mapper. El swap
     * definitivo de PK a id UUID queda diferido al endurecimiento (Fase 4).
     */
    @Id
    @Column(name = "lpn", length = 50)
    private String lpn;

    @Column(nullable = false)
    private String productSku;

    private BigDecimal quantity;

    @Column(name = "batch_number", length = 50)
    private String batchNumber;
    
    private LocalDate expiryDate;

    @Enumerated(EnumType.STRING)
    private InventoryStatus status;

    @Column(nullable = false)
    private String locationCode;

    /**
     * warehouse-hu-location (Fase 2, S3): columnas de V4. La PK técnica sigue
     * siendo lpn durante la ventana de compatibilidad; id es única y no nula
     * (endurecida en V6) y prepara el swap de PK diferido.
     */
    @Column(name = "id")
    private UUID id;

    @Column(name = "hu_id")
    private UUID huId;

    @Column(name = "lot_id", length = 50)
    private String lotId;
}
