package com.juanbenevento.wms.inventory.application.service;

import com.juanbenevento.wms.catalog.application.port.out.ProductRepositoryPort;
import com.juanbenevento.wms.catalog.domain.exception.ProductNotFoundException;
import com.juanbenevento.wms.catalog.domain.model.Product;
import com.juanbenevento.wms.inventory.application.port.in.command.ReceiveInventoryCommand;
import com.juanbenevento.wms.inventory.application.port.in.command.ReceiveMaterialCommand;
import com.juanbenevento.wms.inventory.application.port.in.dto.InventoryItemResponse;
import com.juanbenevento.wms.inventory.application.port.in.dto.ReceiveMaterialResponse;
import com.juanbenevento.wms.inventory.application.port.in.usecases.ReceiveMaterialUseCase;
import com.juanbenevento.wms.inventory.domain.event.StockReceivedEvent;
import com.juanbenevento.wms.inventory.domain.model.MaterialProfile;
import com.juanbenevento.wms.warehouse.domain.exception.LocationNotFoundException;
import com.juanbenevento.wms.shared.domain.valueobject.Dimensions;
import com.juanbenevento.wms.shared.domain.valueobject.WmsConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InboundServiceTest {

    @Mock
    private ProductRepositoryPort productRepository;

    @Mock
    private ReceiveMaterialUseCase receiveMaterialUseCase;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private InboundService inboundService;

    private Product testProduct;

    @BeforeEach
    void setUp() {
        testProduct = Product.create(
                "SKU-TEST",
                "Producto Test",
                "Test description",
                new Dimensions(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.TEN)
        );
    }

    @Test
    @DisplayName("Debe recibir exitosamente delegando en el caso de uso canonical")
    void receiveInventory_Success() {
        LocalDate expiryDate = LocalDate.now().plusDays(30);
        ReceiveInventoryCommand command = new ReceiveInventoryCommand(
                "SKU-TEST", BigDecimal.valueOf(10), "RECEIVING-1", "BATCH-001", expiryDate);

        ReceiveMaterialResponse materialResponse = new ReceiveMaterialResponse(
                "LOT-123", "LPN-TEST1234", UUID.randomUUID(),
                "SKU-TEST", BigDecimal.valueOf(10), MaterialProfile.UnitOfMeasure.UNIDADES,
                "RECEIVING-1", LocalDateTime.now(), WmsConstants.SYSTEM_USER);

        when(productRepository.findBySku("SKU-TEST")).thenReturn(Optional.of(testProduct));
        when(receiveMaterialUseCase.receiveMaterial(any(ReceiveMaterialCommand.class)))
                .thenReturn(materialResponse);

        InventoryItemResponse result = inboundService.receiveInventory(command);

        assertThat(result.sku()).isEqualTo("SKU-TEST");
        assertThat(result.quantity()).isEqualByComparingTo(BigDecimal.valueOf(10));
        assertThat(result.status()).isEqualTo("IN_QUALITY_CHECK");
        assertThat(result.locationCode()).isEqualTo("RECEIVING-1");

        ArgumentCaptor<ReceiveMaterialCommand> captor = ArgumentCaptor.forClass(ReceiveMaterialCommand.class);
        verify(receiveMaterialUseCase).receiveMaterial(captor.capture());
        ReceiveMaterialCommand captured = captor.getValue();
        assertThat(captured.quantity()).isEqualByComparingTo(BigDecimal.valueOf(10));
        assertThat(captured.unit()).isEqualTo(MaterialProfile.UnitOfMeasure.UNIDADES);
        assertThat(captured.locationCode()).isEqualTo("RECEIVING-1");
        assertThat(captured.batchNumber()).isEqualTo("BATCH-001");
        assertThat(captured.performedBy()).isEqualTo(WmsConstants.SYSTEM_USER);

        verify(eventPublisher).publishEvent(any(StockReceivedEvent.class));
    }

    @Test
    @DisplayName("ProductNotFound cuando el producto no existe, sin delegar al caso de uso")
    void receiveInventory_ProductNotFound() {
        ReceiveInventoryCommand command = new ReceiveInventoryCommand(
                "INVALID-SKU", BigDecimal.valueOf(10), "RECEIVING-1", "BATCH-001",
                LocalDate.now().plusDays(30));
        when(productRepository.findBySku("INVALID-SKU")).thenReturn(Optional.empty());

        assertThrows(ProductNotFoundException.class,
                () -> inboundService.receiveInventory(command));

        verify(receiveMaterialUseCase, never()).receiveMaterial(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Propaga LocationNotFoundException del caso de uso canonical")
    void receiveInventory_LocationNotFound() {
        ReceiveInventoryCommand command = new ReceiveInventoryCommand(
                "SKU-TEST", BigDecimal.valueOf(10), "INVALID-LOC", "BATCH-001",
                LocalDate.now().plusDays(30));
        when(productRepository.findBySku("SKU-TEST")).thenReturn(Optional.of(testProduct));
        when(receiveMaterialUseCase.receiveMaterial(any()))
                .thenThrow(new LocationNotFoundException("INVALID-LOC"));

        assertThrows(LocationNotFoundException.class,
                () -> inboundService.receiveInventory(command));

        verify(eventPublisher, never()).publishEvent(any());
    }
}
