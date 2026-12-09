package com.juanbenevento.wms.warehouse.domain.model;

import lombok.Getter;

import java.math.BigDecimal;

/**
 * Línea de contenido de una Handling Unit (feature warehouse-hu-location, Fase 2).
 *
 * <p>La trazabilidad material/lote reside en el contenido de la HU (S10): cada
 * línea referencia el material (product_sku) y el lote (inventory_lots) con su
 * cantidad. La HU completa se mueve; las líneas no cambian de dueño ni de lote.
 */
@Getter
public class HUContentLine {

    private final String productSku;
    private final String lotId;
    private final BigDecimal quantity;

    public HUContentLine(String productSku, String lotId, BigDecimal quantity) {
        if (productSku == null || productSku.isBlank()) {
            throw new IllegalArgumentException("El material del contenido de la HU es requerido");
        }
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La cantidad del contenido de la HU debe ser positiva");
        }
        this.productSku = productSku.trim();
        this.lotId = (lotId != null && !lotId.isBlank()) ? lotId.trim() : null;
        this.quantity = quantity;
    }
}
