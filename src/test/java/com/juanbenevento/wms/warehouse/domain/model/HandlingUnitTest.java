package com.juanbenevento.wms.warehouse.domain.model;

import com.juanbenevento.wms.warehouse.domain.exception.HomogeneityViolationException;
import com.juanbenevento.wms.warehouse.domain.exception.LotMixingNotAllowedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Feature warehouse-hu-location (T4, Fase 2) — S3, S4, S11.
 *
 * Pruebas unitarias del agregado HandlingUnit: contenido homogéneo por
 * material (rechazo de mezcla) y política de lotes (default homogéneo de un
 * lote en el MVP, con hook explícito para la Fase 3).
 */
class HandlingUnitTest {

    private static final String LPN = "LPN-A1B2C3D4";
    private static final String MATERIAL_1 = "HARINA-0001";
    private static final String MATERIAL_2 = "AZUCAR-0002";
    private static final String LOT_1 = "L-2026-041";
    private static final String LOT_2 = "L-2026-042";

    private HandlingUnit hu;

    @BeforeEach
    void setUp() {
        hu = HandlingUnit.createReceiving(LPN, UUID.randomUUID());
    }

    // ------------------------------------------------------------------
    // S3: la HU nace en RECEIVING, sin ubicación y sin contenido
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S3: una HU nueva está en RECEIVING, sin ubicación y sin contenido")
    void newHandlingUnitStartsReceivingWithoutLocationOrContent() {
        assertThat(hu.getLpn()).isEqualTo(LPN);
        assertThat(hu.getStatus()).isEqualTo(HUStatus.RECEIVING);
        assertThat(hu.getCurrentLocationCode()).isNull();
        assertThat(hu.getContent()).isEmpty();
        assertThat(hu.getHuId()).isNotNull();
    }

    // ------------------------------------------------------------------
    // S4/S11: homogeneidad por material
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S4: addContent acepta el primer material/lote y lo registra")
    void firstContentLineIsAccepted() {
        hu.addContent(MATERIAL_1, LOT_1, new BigDecimal("120.5"));

        assertThat(hu.getContent()).hasSize(1);
        assertThat(hu.getContent().get(0).getProductSku()).isEqualTo(MATERIAL_1);
        assertThat(hu.getContent().get(0).getLotId()).isEqualTo(LOT_1);
        assertThat(hu.getContent().get(0).getQuantity()).isEqualByComparingTo("120.5");
    }

    @Test
    @DisplayName("S4: agregar un material distinto se rechaza con violación de homogeneidad")
    void differentMaterialIsRejected() {
        hu.addContent(MATERIAL_1, LOT_1, new BigDecimal("10"));

        assertThatThrownBy(() -> hu.addContent(MATERIAL_2, LOT_1, new BigDecimal("5")))
                .isInstanceOf(HomogeneityViolationException.class)
                .hasMessageContaining(MATERIAL_1)
                .hasMessageContaining(MATERIAL_2);

        assertThat(hu.getContent()).as("el contenido rechazado no debe mutar la HU").hasSize(1);
    }

    // ------------------------------------------------------------------
    // S4/S11: política de lotes — default homogéneo de un lote (MVP)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S4: default homogéneo — un segundo lote del mismo material se rechaza")
    void secondLotIsRejectedByDefaultPolicy() {
        hu.addContent(MATERIAL_1, LOT_1, new BigDecimal("10"));

        assertThatThrownBy(() -> hu.addContent(MATERIAL_1, LOT_2, new BigDecimal("5")))
                .isInstanceOf(LotMixingNotAllowedException.class)
                .hasMessageContaining(LOT_1)
                .hasMessageContaining(LOT_2);

        assertThat(hu.getContent()).hasSize(1);
    }

    @Test
    @DisplayName("S4: con política explícita de mezcla se aceptan varios lotes del mismo material")
    void secondLotIsAcceptedWithExplicitPolicy() {
        hu.addContent(MATERIAL_1, LOT_1, new BigDecimal("10"));
        hu.addContent(MATERIAL_1, LOT_2, new BigDecimal("5"), true);

        assertThat(hu.getContent()).hasSize(2);
        assertThat(hu.getContent())
                .extracting(HUContentLine::getLotId)
                .containsExactlyInAnyOrder(LOT_1, LOT_2);
    }

    @Test
    @DisplayName("S4: mismo material y lote se fusionan sumando cantidad")
    void sameMaterialAndLotMergeQuantity() {
        hu.addContent(MATERIAL_1, LOT_1, new BigDecimal("10"));
        hu.addContent(MATERIAL_1, LOT_1, new BigDecimal("5"));

        assertThat(hu.getContent()).hasSize(1);
        assertThat(hu.getContent().get(0).getQuantity()).isEqualByComparingTo("15");
    }

    @Test
    @DisplayName("S4: cantidad no positiva y material vacío se rechazan")
    void invalidContentIsRejected() {
        assertThatThrownBy(() -> hu.addContent(MATERIAL_1, LOT_1, BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> hu.addContent(" ", LOT_1, BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(hu.getContent()).isEmpty();
    }

    // ------------------------------------------------------------------
    // S3: la HU es dueña de su ubicación — transición de movimiento
    // ------------------------------------------------------------------

    @Test
    @DisplayName("S3: moveToLocation actualiza la ubicación actual de la HU")
    void moveToLocationUpdatesCurrentLocation() {
        HandlingUnit stored = HandlingUnit.fromRepository(
                hu.getHuId(), LPN, hu.getWarehouseId(), "A-01-01", HUStatus.STORED,
                hu.getContent(), 0L);

        stored.moveToLocation("B-02-01");

        assertThat(stored.getCurrentLocationCode()).isEqualTo("B-02-01");
    }

    @Test
    @DisplayName("S3: no se puede mover una HU sin ubicación actual ni una HU bloqueada/despachada")
    void moveIsRejectedWithoutLocationOrFromTerminalStatus() {
        assertThatThrownBy(() -> hu.moveToLocation("B-02-01"))
                .isInstanceOf(IllegalStateException.class);

        HandlingUnit blocked = HandlingUnit.fromRepository(
                hu.getHuId(), LPN, hu.getWarehouseId(), "A-01-01", HUStatus.BLOCKED,
                hu.getContent(), 0L);
        assertThatThrownBy(() -> blocked.moveToLocation("B-02-01"))
                .isInstanceOf(IllegalStateException.class);

        HandlingUnit dispatched = HandlingUnit.fromRepository(
                hu.getHuId(), LPN, hu.getWarehouseId(), "A-01-01", HUStatus.DISPATCHED,
                hu.getContent(), 0L);
        assertThatThrownBy(() -> dispatched.moveToLocation("B-02-01"))
                .isInstanceOf(IllegalStateException.class);
    }
}
