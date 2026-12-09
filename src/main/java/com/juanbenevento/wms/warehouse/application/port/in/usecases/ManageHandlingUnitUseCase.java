package com.juanbenevento.wms.warehouse.application.port.in.usecases;

import com.juanbenevento.wms.warehouse.application.port.in.command.MoveHandlingUnitCommand;
import com.juanbenevento.wms.warehouse.application.port.in.dto.HandlingUnitResponse;

import java.util.List;
import java.util.UUID;

/**
 * Casos de uso del agregado HandlingUnit (Fase 2, S3/S10/S15). Todas las
 * operaciones quedan acotadas al tenant del contexto de seguridad.
 */
public interface ManageHandlingUnitUseCase {

    /** Lista las HUs del tenant (opcionalmente de un warehouse). */
    List<HandlingUnitResponse> getHandlingUnits(UUID warehouseId);

    /** Detalle por LPN (único por tenant). */
    HandlingUnitResponse getHandlingUnit(String lpn);

    /** S10: mueve la HU completa actualizando capacidad de origen/destino en la misma transacción. */
    HandlingUnitResponse move(MoveHandlingUnitCommand command);
}
