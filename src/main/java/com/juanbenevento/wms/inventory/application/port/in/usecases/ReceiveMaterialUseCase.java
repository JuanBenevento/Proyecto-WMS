package com.juanbenevento.wms.inventory.application.port.in.usecases;

import com.juanbenevento.wms.inventory.application.port.in.command.ReceiveMaterialCommand;
import com.juanbenevento.wms.inventory.application.port.in.dto.ReceiveMaterialResponse;

/**
 * Unico caso de uso transaccional de recepcion (D3, S5, S9).
 *
 * <p>Valida material, perfil, lote, ubicacion y capacidad ANTES de persistir;
 * crea o reutiliza el lote, crea/reutiliza la HU con su LPN, y persiste stock
 * + movimiento en una unica transaccion. Sin estados parciales.
 */
public interface ReceiveMaterialUseCase {
    ReceiveMaterialResponse receiveMaterial(ReceiveMaterialCommand command);
}
