package com.juanbenevento.wms.inventory.domain.strategy;

import com.juanbenevento.wms.inventory.application.port.in.AllocationStrategy;
import com.juanbenevento.wms.inventory.application.port.out.InventoryRepositoryPort;
import com.juanbenevento.wms.inventory.application.port.out.LotRepository;
import com.juanbenevento.wms.inventory.domain.model.AllocationContext;
import com.juanbenevento.wms.inventory.domain.model.InventoryItem;
import com.juanbenevento.wms.inventory.domain.model.InventoryStatus;
import com.juanbenevento.wms.inventory.domain.model.Lot;
import com.juanbenevento.wms.inventory.domain.model.LotAllocation;
import com.juanbenevento.wms.inventory.domain.model.LotStatus;
import com.juanbenevento.wms.catalog.domain.model.Product;
import com.juanbenevento.wms.shared.domain.valueobject.BatchNumber;
import com.juanbenevento.wms.shared.domain.valueobject.Dimensions;
import com.juanbenevento.wms.shared.domain.valueobject.Lpn;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("FifoAllocationStrategy")
class FifoAllocationStrategyTest {

    @Mock
    private LotRepository lotRepository;

    @Mock
    private InventoryRepositoryPort inventoryRepository;

    private AllocationStrategy strategy;

    @BeforeEach
    void setUp() {
        strategy = new FifoAllocationStrategy(lotRepository, inventoryRepository);
    }

    @Test
    @DisplayName("orders lots by receivedAt ascending (oldest reception first)")
    void ordersByReceivedAt() {
        Lot lotNewer = createReceivedLot("LOT-002", LocalDateTime.now().plusDays(5));
        Lot lotOlder = createReceivedLot("LOT-001", LocalDateTime.now().minusDays(10));

        when(lotRepository.findActiveLotsForAllocation("HARINA-0001"))
                .thenReturn(List.of(lotNewer, lotOlder));
        whenAvailable(List.of(
                item("LOT-001", new BigDecimal("40")),
                item("LOT-002", new BigDecimal("40"))
        ));

        AllocationContext context = AllocationContext.of(new BigDecimal("40"));
        List<LotAllocation> result = strategy.selectLots("HARINA-0001", new BigDecimal("40"), context);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).lotNumber()).isEqualTo("LOT-001");
        assertThat(result.get(0).quantity()).isEqualByComparingTo(new BigDecimal("40"));
    }

    @Test
    @DisplayName("does not allocate more than the effective available quantity of a lot")
    void respectsEffectiveAvailability() {
        Lot lot = createReceivedLot("LOT-001", LocalDateTime.now().minusDays(10));

        when(lotRepository.findActiveLotsForAllocation("HARINA-0001"))
                .thenReturn(List.of(lot));
        // Effective availability is 10 units, not the placeholder 100
        whenAvailable(List.of(item("LOT-001", new BigDecimal("10"))));

        AllocationContext context = AllocationContext.of(new BigDecimal("100"));
        List<LotAllocation> result = strategy.selectLots("HARINA-0001", new BigDecimal("100"), context);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).quantity()).isEqualByComparingTo(new BigDecimal("10"));
    }

    @Test
    @DisplayName("allocates across multiple lots when the first is insufficient")
    void allocatesAcrossMultipleLots() {
        Lot lotFirst = createReceivedLot("LOT-001", LocalDateTime.now().minusDays(20));
        Lot lotSecond = createReceivedLot("LOT-002", LocalDateTime.now().minusDays(10));

        when(lotRepository.findActiveLotsForAllocation("HARINA-0001"))
                .thenReturn(List.of(lotFirst, lotSecond));
        whenAvailable(List.of(
                item("LOT-001", new BigDecimal("30")),
                item("LOT-002", new BigDecimal("30"))
        ));

        AllocationContext context = AllocationContext.of(new BigDecimal("50"));
        List<LotAllocation> result = strategy.selectLots("HARINA-0001", new BigDecimal("50"), context);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).lotNumber()).isEqualTo("LOT-001");
        assertThat(result.get(0).quantity()).isEqualByComparingTo(new BigDecimal("30"));
        assertThat(result.get(1).lotNumber()).isEqualTo("LOT-002");
        assertThat(result.get(1).quantity()).isEqualByComparingTo(new BigDecimal("20"));
    }

    @Test
    @DisplayName("excludes expired lots")
    void excludesExpired() {
        Lot expiredLot = Lot.createReceived(
                "LOT-EXPIRED", "HARINA-0001", "BATCH",
                LocalDate.now().minusDays(10), "Origin",
                LocalDate.now().minusDays(1), null, null, null, null,
                LocalDateTime.now().minusDays(30));

        when(lotRepository.findActiveLotsForAllocation("HARINA-0001"))
                .thenReturn(List.of(expiredLot));

        AllocationContext context = AllocationContext.of(new BigDecimal("10"));
        List<LotAllocation> result = strategy.selectLots("HARINA-0001", new BigDecimal("10"), context);

        assertThat(result).isEmpty();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Lot createReceivedLot(String lotNumber, LocalDateTime receivedAt) {
        return Lot.createReceived(
                lotNumber, "HARINA-0001", "BATCH",
                LocalDate.now().minusDays(10), "Origin",
                LocalDate.now().plusYears(1), null, null, null, null,
                receivedAt);
    }

    private void whenAvailable(List<InventoryItem> items) {
        when(inventoryRepository.findByProduct("HARINA-0001")).thenReturn(items);
    }

    private InventoryItem item(String lotNumber, BigDecimal quantity) {
        Product product = Product.create(
                "HARINA-0001", "Harina", "Trigo",
                new Dimensions(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE));
        InventoryItem item = InventoryItem.createReceived(
                Lpn.generate(), "HARINA-0001", product, quantity,
                BatchNumber.of("BATCH"), LocalDate.now().plusYears(1),
                "LOC-01", UUID.randomUUID(), lotNumber);
        item.setStatus(InventoryStatus.AVAILABLE);
        return item;
    }
}
