package com.juanbenevento.wms.warehouse.domain.model;

import com.juanbenevento.wms.catalog.domain.model.Product;
import com.juanbenevento.wms.inventory.domain.model.InventoryItem;
import com.juanbenevento.wms.shared.domain.exception.LocationCapacityExceededException;
import com.juanbenevento.wms.shared.domain.valueobject.BatchNumber;
import com.juanbenevento.wms.shared.domain.valueobject.Dimensions;
import com.juanbenevento.wms.shared.domain.valueobject.Lpn;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Feature warehouse-hu-location (T4, Fase 2) — S13, decisión D4.
 *
 * La ocupación persistida (current_weight / current_volume) deja de
 * recalcularse desde items hidratados (bug conocido: fromRepository sin
 * Product ponía todo a cero) y pasa a actualizarse por deltas.
 */
class LocationTransactionalCapacityTest {

    private Product productOf(double unitWeight, double unitVolume) {
        // volumen por unidad = ancho * alto * profundidad
        Dimensions dims = new Dimensions(
                new BigDecimal("1.0"), new BigDecimal("1.0"), new BigDecimal("1.0"),
                new BigDecimal(String.valueOf(unitWeight)));
        return new Product(UUID.randomUUID(), "SKU-CAP", "Producto capacidad", "Desc", dims, 1L);
    }

    private InventoryItem itemWithProduct(Product product, BigDecimal quantity, String location) {
        return InventoryItem.createReceived(
                Lpn.generate(), product.getSku(), product, quantity,
                BatchNumber.of("BATCH-1"), LocalDate.now().plusYears(1), location);
    }

    private InventoryItem itemWithoutProduct(String lpn, String location) {
        return InventoryItem.fromRepository(
                Lpn.of(lpn), "SKU-HIDRATADO", new BigDecimal("2"),
                BatchNumber.of("BATCH-1"), null,
                com.juanbenevento.wms.inventory.domain.model.InventoryStatus.AVAILABLE,
                location, 0L);
    }

    @Test
    @DisplayName("S13/D4: la reconstrucción desde repositorio conserva la ocupación persistida")
    void fromRepositoryPreservesPersistedOccupancy() {
        Location location = Location.fromRepository(
                "H-01-01", "H", "01", "01", ZoneType.DRY_STORAGE, LocationType.SELECTIVE,
                UUID.randomUUID(), "DEP-H-01-01",
                new BigDecimal("1000"), new BigDecimal("1000"),
                List.of(itemWithoutProduct("LPN-AAAA0001", "H-01-01")),
                new BigDecimal("40"), new BigDecimal("16"),
                3L);

        assertThat(location.getCurrentWeight())
                .as("el peso persistido no debe recalcularse a cero por items sin Product")
                .isEqualByComparingTo("40");
        assertThat(location.getCurrentVolume()).isEqualByComparingTo("16");
        assertThat(location.getVersion()).isEqualTo(3L);
    }

    @Test
    @DisplayName("S13/D4: consolidateLoad suma deltas sobre la ocupación persistida")
    void consolidateLoadAppliesDeltaOverPersistedOccupancy() {
        Product product = productOf(10.0, 1.0);
        Location location = Location.fromRepository(
                "H-01-01", "H", "01", "01", ZoneType.DRY_STORAGE, LocationType.SELECTIVE,
                UUID.randomUUID(), "DEP-H-01-01",
                new BigDecimal("1000"), new BigDecimal("1000"),
                List.of(),
                new BigDecimal("40"), new BigDecimal("16"),
                3L);

        location.consolidateLoad(itemWithProduct(product, new BigDecimal("2"), "H-01-01"));

        assertThat(location.getCurrentWeight()).isEqualByComparingTo("60");
        assertThat(location.getCurrentVolume()).isEqualByComparingTo("18");
    }

    @Test
    @DisplayName("S13/D4: consolidateLoad excedida lanza excepción y no cambia la ocupación")
    void consolidateLoadOverCapacityKeepsOccupancy() {
        Product product = productOf(10.0, 1.0);
        Location location = Location.fromRepository(
                "H-01-01", "H", "01", "01", ZoneType.DRY_STORAGE, LocationType.SELECTIVE,
                UUID.randomUUID(), "DEP-H-01-01",
                new BigDecimal("50"), new BigDecimal("1000"),
                List.of(),
                new BigDecimal("40"), new BigDecimal("16"),
                3L);

        assertThatThrownBy(() -> location.consolidateLoad(itemWithProduct(product, new BigDecimal("2"), "H-01-01")))
                .isInstanceOf(LocationCapacityExceededException.class);

        assertThat(location.getCurrentWeight()).isEqualByComparingTo("40");
        assertThat(location.getCurrentVolume()).isEqualByComparingTo("16");
    }

    @Test
    @DisplayName("S13/D4: releaseLoad resta la carga del item sin recalcular desde items hidratados")
    void releaseLoadSubtractsDelta() {
        Product product = productOf(10.0, 1.0);
        InventoryItem item = itemWithProduct(product, new BigDecimal("2"), "H-01-01");
        Location location = Location.fromRepository(
                "H-01-01", "H", "01", "01", ZoneType.DRY_STORAGE, LocationType.SELECTIVE,
                UUID.randomUUID(), "DEP-H-01-01",
                new BigDecimal("1000"), new BigDecimal("1000"),
                List.of(item),
                new BigDecimal("60"), new BigDecimal("18"),
                3L);

        location.releaseLoad(item);

        assertThat(location.getCurrentWeight()).isEqualByComparingTo("40");
        assertThat(location.getCurrentVolume()).isEqualByComparingTo("16");
        assertThat(location.getItems()).isEmpty();
    }

    @Test
    @DisplayName("S13/D4: applyOccupancyDelta valida capacidad y suma; removeOccupancyDelta resta")
    void occupancyDeltaMethods() {
        Location location = Location.fromRepository(
                "H-01-01", "H", "01", "01", ZoneType.DRY_STORAGE, LocationType.SELECTIVE,
                UUID.randomUUID(), "DEP-H-01-01",
                new BigDecimal("100"), new BigDecimal("100"),
                List.of(),
                new BigDecimal("40"), new BigDecimal("16"),
                3L);

        location.applyOccupancyDelta(new BigDecimal("20"), new BigDecimal("2"));
        assertThat(location.getCurrentWeight()).isEqualByComparingTo("60");
        assertThat(location.getCurrentVolume()).isEqualByComparingTo("18");

        location.removeOccupancyDelta(new BigDecimal("60"), new BigDecimal("18"));
        assertThat(location.getCurrentWeight()).isEqualByComparingTo("0");
        assertThat(location.getCurrentVolume()).isEqualByComparingTo("0");

        assertThatThrownBy(() -> location.applyOccupancyDelta(new BigDecimal("101"), BigDecimal.ZERO))
                .isInstanceOf(LocationCapacityExceededException.class);
        assertThat(location.getCurrentWeight()).isEqualByComparingTo("0");
    }
}
