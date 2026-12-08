package com.juanbenevento.wms.inventory.application.service;

import com.juanbenevento.wms.catalog.application.port.out.ProductRepositoryPort;
import com.juanbenevento.wms.catalog.domain.exception.ProductNotFoundException;
import com.juanbenevento.wms.catalog.domain.model.Product;
import com.juanbenevento.wms.inventory.application.port.in.command.ReceiveMaterialCommand;
import com.juanbenevento.wms.inventory.application.port.in.dto.ReceiveMaterialResponse;
import com.juanbenevento.wms.inventory.application.port.in.usecases.ReceiveMaterialUseCase;
import com.juanbenevento.wms.inventory.application.port.out.InventoryRepositoryPort;
import com.juanbenevento.wms.inventory.application.port.out.LotRepository;
import com.juanbenevento.wms.inventory.application.port.out.MaterialProfileRepositoryPort;
import com.juanbenevento.wms.inventory.application.port.out.MovementRepository;
import com.juanbenevento.wms.inventory.domain.event.StockReceivedEvent;
import com.juanbenevento.wms.inventory.domain.model.InventoryItem;
import com.juanbenevento.wms.inventory.domain.model.InventoryMovement;
import com.juanbenevento.wms.inventory.domain.model.Lot;
import com.juanbenevento.wms.inventory.domain.model.LotStatus;
import com.juanbenevento.wms.inventory.domain.model.MaterialProfile;
import com.juanbenevento.wms.inventory.domain.model.TemperatureRange;
import com.juanbenevento.wms.shared.domain.valueobject.BatchNumber;
import com.juanbenevento.wms.shared.domain.valueobject.Lpn;
import com.juanbenevento.wms.shared.infrastructure.tenant.TenantContext;
import com.juanbenevento.wms.warehouse.application.port.out.HandlingUnitRepositoryPort;
import com.juanbenevento.wms.warehouse.application.port.out.LocationRepositoryPort;
import com.juanbenevento.wms.warehouse.domain.exception.LocationNotFoundException;
import com.juanbenevento.wms.warehouse.domain.model.HandlingUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Recepcion canonica y transaccional (Fase 3, items 3.2).
 *
 * <p>Fallo cerrado por tenant: si no hay {@link TenantContext} activo la
 * operacion se rechaza antes de tocar cualquier dato (S15).
 */
@Service
@RequiredArgsConstructor
public class ReceiveMaterialService implements ReceiveMaterialUseCase {

    private final ProductRepositoryPort productRepository;
    private final MaterialProfileRepositoryPort materialProfileRepository;
    private final LotRepository lotRepository;
    private final LocationRepositoryPort locationRepository;
    private final HandlingUnitRepositoryPort handlingUnitRepository;
    private final InventoryRepositoryPort inventoryRepository;
    private final MovementRepository movementRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public ReceiveMaterialResponse receiveMaterial(ReceiveMaterialCommand command) {
        TenantContext.getTenantId(); // fail-closed: sin tenant, no hay recepcion

        Product product = productRepository.findBySku(command.productSku())
                .orElseThrow(() -> new ProductNotFoundException(command.productSku()));

        MaterialProfile profile = materialProfileRepository.findBySku(command.productSku())
                .orElseGet(() -> MaterialProfile.defaultProfile(command.productSku()));

        BigDecimal baseQuantity = profile.toBaseUnit(command.quantity(), command.unit());

        // Lote: reutilizar si existe para (sku, batchNumber) y esta disponible;
        // crear si no. Nunca deja lotes huérfanos ni estados parciales.
        Lot lot = lotRepository.findByProductSku(command.productSku()).stream()
                .filter(l -> l.getStatus() == LotStatus.ACTIVE
                        && command.batchNumber().equals(l.getBatchNumber()))
                .findFirst()
                .orElseGet(() -> createLot(command));

        // Ubicacion: validar capacidad antes de tocar nada
        var location = locationRepository.findByCode(command.locationCode())
                .orElseThrow(() -> new LocationNotFoundException(command.locationCode()));
        BigDecimal incomingWeight = product.getDimensions().weight().multiply(baseQuantity);
        BigDecimal incomingVolume = product.getDimensions().calculateVolume().multiply(baseQuantity);
        location.applyOccupancyDelta(incomingWeight, incomingVolume); // lanza si no cabe

        // HU: dueña de su ubicacion fisica, contenido homogéneo segun el perfil
        String lpn = Lpn.generate().getValue();
        HandlingUnit hu = HandlingUnit.createReceiving(lpn, location.getWarehouseId());
        hu.addContent(command.productSku(), lot.getLotNumber(), baseQuantity, profile.isLotMixingAllowed());

        // Persistencia en una unica transaccion
        Lot savedLot = lotRepository.save(lot);
        HandlingUnit savedHu = handlingUnitRepository.save(hu);
        InventoryItem item = InventoryItem.createReceived(
                Lpn.fromRaw(lpn), command.productSku(), product, baseQuantity,
                BatchNumber.of(command.batchNumber()), command.expiryDate(),
                command.locationCode(), savedHu.getHuId(), savedLot.getLotNumber());
        inventoryRepository.save(item);
        locationRepository.save(location);

        // Trazabilidad del movimiento de recepcion
        InventoryMovement movement = InventoryMovement.receive(
                savedLot.getLotNumber(), baseQuantity, command.locationCode(), command.performedBy());
        movementRepository.save(movement);

        eventPublisher.publishEvent(new StockReceivedEvent(
                lpn, command.productSku(), baseQuantity, command.locationCode(),
                command.performedBy(), command.receivedAt()));

        return new ReceiveMaterialResponse(
                savedLot.getLotNumber(), lpn, savedHu.getHuId(),
                command.productSku(), baseQuantity, profile.getBaseUnit(),
                command.locationCode(), command.receivedAt(), command.performedBy());
    }

    private Lot createLot(ReceiveMaterialCommand command) {
        String lotNumber = command.lotNumber();
        if (lotNumber == null || lotNumber.isBlank()) {
            lotNumber = "LOT-" + UUID.randomUUID();
        } else if (lotRepository.findByLotNumber(lotNumber).isPresent()) {
            throw new IllegalArgumentException("El lote ya existe: " + lotNumber);
        }

        TemperatureRange temperatureRange = temperatureRange(command);
        Map<String, String> metadata = command.metadata() != null ? command.metadata() : Map.of();

        return Lot.createReceived(
                lotNumber, command.productSku(), command.batchNumber(),
                command.productionDate(), command.origin(), command.expiryDate(),
                temperatureRange, command.netWeight(), command.grossWeight(),
                metadata, command.receivedAt());
    }

    private TemperatureRange temperatureRange(ReceiveMaterialCommand command) {
        if (command.minTemperature() == null && command.maxTemperature() == null) {
            return null;
        }
        if (command.minTemperature() == null || command.maxTemperature() == null) {
            throw new IllegalArgumentException("Se requieren ambas temperaturas (min y max) para el rango");
        }
        return TemperatureRange.of(command.minTemperature(), command.maxTemperature());
    }

}
