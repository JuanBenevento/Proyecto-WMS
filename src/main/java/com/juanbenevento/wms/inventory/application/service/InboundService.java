package com.juanbenevento.wms.inventory.application.service;

import com.juanbenevento.wms.catalog.application.port.out.ProductRepositoryPort;
import com.juanbenevento.wms.catalog.domain.exception.ProductNotFoundException;
import com.juanbenevento.wms.catalog.domain.model.Product;
import com.juanbenevento.wms.inventory.application.port.in.command.ReceiveInventoryCommand;
import com.juanbenevento.wms.inventory.application.port.in.command.ReceiveMaterialCommand;
import com.juanbenevento.wms.inventory.application.port.in.dto.InventoryItemResponse;
import com.juanbenevento.wms.inventory.application.port.in.dto.ReceiveMaterialResponse;
import com.juanbenevento.wms.inventory.application.port.in.usecases.ReceiveInventoryUseCase;
import com.juanbenevento.wms.inventory.application.port.in.usecases.ReceiveMaterialUseCase;
import com.juanbenevento.wms.inventory.domain.event.StockReceivedEvent;
import com.juanbenevento.wms.inventory.domain.model.InventoryStatus;
import com.juanbenevento.wms.inventory.domain.model.MaterialProfile;
import com.juanbenevento.wms.shared.domain.valueobject.WmsConstants;
import com.juanbenevento.wms.shared.infrastructure.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Fachada de {@link ReceiveMaterialUseCase} para el endpoint
 * {@code POST /api/v1/inventory/receive}. Mantiene el contrato de request y
 * response de {@link ReceiveInventoryCommand}/{@link InventoryItemResponse}
 * (S8, S12): mismo modelo canonical que el flujo de {@code /receipts}.
 */
@Service
@RequiredArgsConstructor
public class InboundService implements ReceiveInventoryUseCase {

    private final ProductRepositoryPort productRepository;
    private final ReceiveMaterialUseCase receiveMaterialUseCase;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public InventoryItemResponse receiveInventory(ReceiveInventoryCommand command) {
        Product product = productRepository.findBySku(command.productSku())
                .orElseThrow(() -> new ProductNotFoundException(command.productSku()));

        ReceiveMaterialCommand material = toMaterialCommand(command);
        ReceiveMaterialResponse response = receiveMaterialUseCase.receiveMaterial(material);

        eventPublisher.publishEvent(new StockReceivedEvent(
                response.lpn(), response.productSku(), response.baseQuantity(),
                response.locationCode(), response.receivedBy(), response.receivedAt()));

        return new InventoryItemResponse(
                response.lpn(),
                response.productSku(),
                product.getName(),
                response.baseQuantity(),
                InventoryStatus.IN_QUALITY_CHECK.name(),
                command.batchNumber(),
                command.expiryDate(),
                response.locationCode());
    }

    private ReceiveMaterialCommand toMaterialCommand(ReceiveInventoryCommand command) {
        TenantContext.getTenantId(); // fail-closed: sin tenant no hay recepcion
        return new ReceiveMaterialCommand(
                command.productSku(), command.quantity(),
                MaterialProfile.UnitOfMeasure.UNIDADES,
                command.locationCode(), command.batchNumber(), command.expiryDate(),
                null, null, null, null, null, null, null, null,
                getCurrentUser());
    }

    private String getCurrentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : WmsConstants.SYSTEM_USER;
    }
}
