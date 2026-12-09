package com.juanbenevento.wms.inventory.domain.model;

import com.juanbenevento.wms.catalog.domain.model.Product;
import com.juanbenevento.wms.shared.domain.valueobject.BatchNumber;
import com.juanbenevento.wms.shared.domain.valueobject.Lpn;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Getter
public class InventoryItem {
    
    private final Lpn lpn;
    private final String productSku;
    private final Product product;
    private BigDecimal quantity;
    private final BatchNumber batchNumber;
    private final LocalDate expiryDate;
    private InventoryStatus status;
    private String locationCode;
    private Long version;

    /**
     * warehouse-hu-location (Fase 2, S3): identidad técnica UUID y FKs de la
     * cadena canónica Material → Lot → HU → Location. La columna lpn se
     * conserva durante la ventana de compatibilidad (seguimos usándola como
     * PK técnica); el swap definitivo de PK queda diferido al endurecimiento
     * (V6/Phase 4).
     */
    private UUID id;
    private UUID huId;
    private String lotId;

    public InventoryItem(Lpn lpn, String productSku, Product product, 
                         BigDecimal quantity, BatchNumber batchNumber,
                         LocalDate expiryDate, InventoryStatus status, 
                         String locationCode, Long version) {
        this(lpn, productSku, product, quantity, batchNumber, expiryDate,
                status, locationCode, version, null, null, null);
    }

    public InventoryItem(Lpn lpn, String productSku, Product product,
                         BigDecimal quantity, BatchNumber batchNumber,
                         LocalDate expiryDate, InventoryStatus status,
                         String locationCode, Long version,
                         UUID id, UUID huId, String lotId) {
        this.lpn = lpn;
        this.productSku = productSku;
        this.product = product;
        this.quantity = quantity;
        this.batchNumber = batchNumber;
        this.expiryDate = expiryDate;
        this.status = status;
        this.locationCode = locationCode;
        this.version = version;
        this.id = id;
        this.huId = huId;
        this.lotId = lotId;
    }

    // --- FACTORY METHODS ---

    /**
     * Crea un nuevo InventoryItem durante la recepción.
     */
    public static InventoryItem createReceived(Lpn lpn, String productSku, Product product,
                                                BigDecimal quantity, BatchNumber batchNumber,
                                                LocalDate expiryDate, String locationCode) {
        return createReceived(lpn, productSku, product, quantity, batchNumber,
                expiryDate, locationCode, null, null);
    }

    /**
     * S3 — Recepción con enlace explícito a la HU y al lote (cadena canónica).
     */
    public static InventoryItem createReceived(Lpn lpn, String productSku, Product product,
                                                BigDecimal quantity, BatchNumber batchNumber,
                                                LocalDate expiryDate, String locationCode,
                                                UUID huId, String lotId) {
        return new InventoryItem(
                lpn,
                productSku,
                product,
                quantity,
                batchNumber,
                expiryDate,
                InventoryStatus.IN_QUALITY_CHECK,
                locationCode,
                null,
                null,
                huId,
                lotId
        );
    }

    /**
     * Reconstruye un InventoryItem desde la DB (sin Product).
     */
    public static InventoryItem fromRepository(Lpn lpn, String productSku, BigDecimal quantity,
                                               BatchNumber batchNumber, LocalDate expiryDate,
                                               InventoryStatus status, String locationCode, Long version) {
        return fromRepository(lpn, productSku, quantity, batchNumber, expiryDate,
                status, locationCode, version, null, null, null);
    }

    /**
     * S3 — Reconstrucción con identidad técnica y FKs (id, hu_id, lot_id).
     */
    public static InventoryItem fromRepository(Lpn lpn, String productSku, BigDecimal quantity,
                                               BatchNumber batchNumber, LocalDate expiryDate,
                                               InventoryStatus status, String locationCode, Long version,
                                               UUID id, UUID huId, String lotId) {
        return new InventoryItem(lpn, productSku, null, quantity, batchNumber, 
                                 expiryDate, status, locationCode, version,
                                 id, huId, lotId);
    }

    // --- LÓGICA DE NEGOCIO ---

    public void addQuantity(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La cantidad a agregar debe ser positiva");
        }
        this.quantity = this.quantity.add(amount);
    }

    public void setQuantity(BigDecimal newQuantity) {
        if (newQuantity == null || newQuantity.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("La cantidad no puede ser negativa");
        }
        this.quantity = newQuantity;
    }

    public void setStatus(InventoryStatus status) {
        this.status = status;
    }

    public void moveTo(String newLocationCode) {
        if (newLocationCode == null || newLocationCode.isBlank()) {
            throw new IllegalArgumentException("El código de ubicación destino es obligatorio");
        }
        this.locationCode = newLocationCode;
    }

    public void approveQualityCheck() {
        if (this.status == InventoryStatus.IN_QUALITY_CHECK) {
            this.status = InventoryStatus.AVAILABLE;
        }
    }

    public BigDecimal calculateTotalWeight() {
        if (product == null || product.getDimensions() == null) {
            return BigDecimal.ZERO;
        }
        return product.getDimensions().weight().multiply(this.quantity);
    }

    public BigDecimal calculateTotalVolume() {
        if (product == null || product.getDimensions() == null) {
            return BigDecimal.ZERO;
        }
        return product.getDimensions().calculateVolume().multiply(this.quantity);
    }
}
