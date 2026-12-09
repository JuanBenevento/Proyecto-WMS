package com.juanbenevento.wms.warehouse.domain.model;

import com.juanbenevento.wms.warehouse.domain.exception.HomogeneityViolationException;
import com.juanbenevento.wms.warehouse.domain.exception.LotMixingNotAllowedException;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Agregado raíz {@code HandlingUnit} (feature warehouse-hu-location, Fase 2 —
 * S3, S4, S11).
 *
 * <p>El LPN identifica a la HU y la HU es dueña de su ubicación física actual
 * (nullable solo mientras está en RECEIVING/DISPATCHING). Su contenido es
 * homogéneo por material y, en el MVP, por lote salvo política explícita
 * (D2): la validación vive aquí, no en el servicio.
 *
 * <p>El versionado optimista ({@code version}) serializa los movimientos
 * concurrentes sobre la misma HU.
 */
@Getter
public class HandlingUnit {

    private final UUID huId;
    private final String lpn;
    private final UUID warehouseId;
    private final String tenantId;
    private String currentLocationCode;
    private HUStatus status;
    private final List<HUContentLine> content;
    private final Long version;

    private HandlingUnit(UUID huId, String lpn, UUID warehouseId, String tenantId,
                         String currentLocationCode, HUStatus status,
                         List<HUContentLine> content, Long version) {
        if (lpn == null || lpn.isBlank()) {
            throw new IllegalArgumentException("El LPN de la unidad de manejo es requerido");
        }
        if (warehouseId == null) {
            throw new IllegalArgumentException("El warehouse de la unidad de manejo es requerido");
        }
        this.huId = huId;
        this.lpn = lpn.trim();
        this.warehouseId = warehouseId;
        this.tenantId = tenantId;
        this.currentLocationCode = currentLocationCode;
        this.status = status;
        this.content = (content != null) ? new ArrayList<>(content) : new ArrayList<>();
        this.version = version;
    }

    // --- FACTORY METHODS (DDD) ---

    /**
     * Crea la HU al iniciar una recepción: sin ubicación todavía y sin contenido.
     */
    public static HandlingUnit createReceiving(String lpn, UUID warehouseId) {
        return new HandlingUnit(UUID.randomUUID(), lpn, warehouseId, null, null,
                HUStatus.RECEIVING, new ArrayList<>(), null);
    }

    /**
     * Reconstruye la HU desde la base de datos, con su contenido derivado del
     * stock ligado por FK (inventory_items.hu_id).
     */
    public static HandlingUnit fromRepository(UUID huId, String lpn, UUID warehouseId,
                                              String currentLocationCode, HUStatus status,
                                              List<HUContentLine> content, Long version) {
        return fromRepository(huId, lpn, warehouseId, null, currentLocationCode, status, content, version);
    }

    public static HandlingUnit fromRepository(UUID huId, String lpn, UUID warehouseId, String tenantId,
                                              String currentLocationCode, HUStatus status,
                                              List<HUContentLine> content, Long version) {
        return new HandlingUnit(huId, lpn, warehouseId, tenantId, currentLocationCode, status, content, version);
    }

    // --- LÓGICA DE NEGOCIO ---

    /**
     * S4/S11 — Agrega contenido validando la homogeneidad: exactamente un
     * material y, salvo política explícita del material ({@code lotMixingAllowed},
     * D2 — hook para los perfiles de la Fase 3), exactamente un lote.
     */
    public void addContent(String productSku, String lotId, BigDecimal quantity) {
        addContent(productSku, lotId, quantity, false);
    }

    public void addContent(String productSku, String lotId, BigDecimal quantity, boolean lotMixingAllowed) {
        HUContentLine incoming = new HUContentLine(productSku, lotId, quantity);

        if (!content.isEmpty()) {
            HUContentLine first = content.get(0);

            if (!first.getProductSku().equals(incoming.getProductSku())) {
                throw new HomogeneityViolationException(this.lpn, first.getProductSku(), incoming.getProductSku());
            }

            boolean differentLot = !java.util.Objects.equals(first.getLotId(), incoming.getLotId());
            if (differentLot && !lotMixingAllowed) {
                throw new LotMixingNotAllowedException(this.lpn,
                        String.valueOf(first.getLotId()), String.valueOf(incoming.getLotId()));
            }
        }

        Optional<HUContentLine> existing = content.stream()
                .filter(l -> l.getProductSku().equals(incoming.getProductSku())
                        && java.util.Objects.equals(l.getLotId(), incoming.getLotId()))
                .findFirst();

        if (existing.isPresent()) {
            HUContentLine merged = new HUContentLine(
                    existing.get().getProductSku(),
                    existing.get().getLotId(),
                    existing.get().getQuantity().add(incoming.getQuantity()));
            content.set(content.indexOf(existing.get()), merged);
        } else {
            content.add(incoming);
        }
    }

    /**
     * S3 — La HU es dueña de su ubicación: el movimiento completo actualiza
     * únicamente su ubicación actual; el contenido no cambia.
     */
    public void moveToLocation(String targetLocationCode) {
        if (targetLocationCode == null || targetLocationCode.isBlank()) {
            throw new IllegalArgumentException("La ubicación destino de la HU es obligatoria");
        }
        if (this.status == HUStatus.DISPATCHED || this.status == HUStatus.BLOCKED) {
            throw new IllegalStateException("No se puede mover una unidad de manejo en estado " + this.status);
        }
        if (this.currentLocationCode == null || this.currentLocationCode.isBlank()) {
            throw new IllegalStateException("La unidad de manejo " + this.lpn + " no tiene ubicación actual");
        }
        this.currentLocationCode = targetLocationCode.trim();
    }
}
