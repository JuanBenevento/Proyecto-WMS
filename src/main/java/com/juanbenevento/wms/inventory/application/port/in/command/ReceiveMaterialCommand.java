package com.juanbenevento.wms.inventory.application.port.in.command;

import com.juanbenevento.wms.inventory.domain.model.MaterialProfile;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;

/**
 * Comando canonico de recepcion de mercaderia (warehouse-hu-location, Fase 3,
 * S5/S9). Entrada unica para ambos flujos legales: materias primas y producto
 * terminado. La cantidad se expresa en cualquier unidad soportada por el
 * perfil del material y se convierte a la unidad base del perfil.
 */
public record ReceiveMaterialCommand(

        String productSku,

        BigDecimal quantity,

        MaterialProfile.UnitOfMeasure unit,

        String locationCode,

        String batchNumber,

        LocalDate expiryDate,

        LocalDate productionDate,

        String origin,

        BigDecimal minTemperature,

        BigDecimal maxTemperature,

        BigDecimal netWeight,

        BigDecimal grossWeight,

        Map<String, String> metadata,

        String lotNumber,     // opcional: si se omite se genera automaticamente

        String performedBy

) {

    public ReceiveMaterialCommand {
        Objects.requireNonNull(productSku, "El SKU del producto es requerido");
        Objects.requireNonNull(quantity, "La cantidad es requerida");
        if (quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La cantidad debe ser mayor a 0");
        }
        Objects.requireNonNull(unit, "La unidad de medida es requerida");
        Objects.requireNonNull(locationCode, "El codigo de ubicacion es requerido");
        Objects.requireNonNull(batchNumber, "El numero de lote es requerido");
        Objects.requireNonNull(performedBy, "El operador es requerido");
    }

    public LocalDateTime receivedAt() {
        return LocalDateTime.now();
    }
}
