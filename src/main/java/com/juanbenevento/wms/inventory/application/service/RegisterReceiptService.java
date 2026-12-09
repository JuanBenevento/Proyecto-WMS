package com.juanbenevento.wms.inventory.application.service;

import com.juanbenevento.wms.inventory.application.port.in.command.ReceiveMaterialCommand;
import com.juanbenevento.wms.inventory.application.port.in.dto.ReceiveMaterialResponse;
import com.juanbenevento.wms.inventory.application.port.in.usecases.ReceiveMaterialUseCase;
import com.juanbenevento.wms.inventory.application.RegisterReceiptCommand;
import com.juanbenevento.wms.inventory.application.ReceiptResponse;
import com.juanbenevento.wms.inventory.domain.model.MaterialProfile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;



/**
 * Fachada de {@link ReceiveMaterialUseCase} para el endpoint
 * {@code POST /api/v1/inventory/receipts}. Conserva el contrato de
 * {@link RegisterReceiptCommand}/{@link ReceiptResponse} pero produce el mismo
 * modelo canonical que {@code /receive} (S5, S8, S12).
 */
@Slf4j
@Service
public class RegisterReceiptService {

    private final ReceiveMaterialUseCase receiveMaterialUseCase;

    public RegisterReceiptService(ReceiveMaterialUseCase receiveMaterialUseCase) {
        this.receiveMaterialUseCase = receiveMaterialUseCase;
    }

    /**
     * Registra una recepcion de mercaderia, creando lote y movimiento de
     * recepcion de forma atomica junto con stock y HU.
     *
     * @param command comando de recibo
     * @response de recibo
     */
    @Transactional
    public ReceiptResponse execute(RegisterReceiptCommand command) {
        log.info("Registering receipt for SKU={}, qty={}, location={}",
                command.productSku(), command.quantity(), command.locationCode());

        ReceiveMaterialCommand material = new ReceiveMaterialCommand(
                command.productSku(), command.quantity(),
                MaterialProfile.UnitOfMeasure.UNIDADES,
                command.locationCode(), command.batchNumber(),
                command.expiryDate(), command.productionDate(), command.origin(),
                command.minTemperature(), command.maxTemperature(),
                command.netWeight(), command.grossWeight(),
                command.metadata(), command.lotNumber(), command.performedBy());

        ReceiveMaterialResponse response = receiveMaterialUseCase.receiveMaterial(material);

        log.info("Receipt registered: lot={}, lpn={}, huId={}",
                response.lotNumber(), response.lpn(), response.huId());

        return new ReceiptResponse(
                response.lotNumber(), response.productSku(), response.baseQuantity(),
                response.locationCode(), response.receivedAt(), response.receivedBy());
    }
}
