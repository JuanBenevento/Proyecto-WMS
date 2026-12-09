package com.juanbenevento.wms.warehouse.application.port.out;

import com.juanbenevento.wms.warehouse.domain.model.HandlingUnit;
import com.juanbenevento.wms.warehouse.domain.model.HUContentLine;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto de persistencia del agregado HandlingUnit (Fase 2). Todas las
 * lecturas/escrituras quedan acotadas al tenant del contexto (S15).
 */
public interface HandlingUnitRepositoryPort {

    HandlingUnit save(HandlingUnit handlingUnit);

    Optional<HandlingUnit> findByLpn(String lpn, String tenantId);

    List<HandlingUnit> findAll(String tenantId);

    List<HandlingUnit> findAllByWarehouse(UUID warehouseId, String tenantId);

    /** Contenido actual de la HU, derivado del stock ligado por FK (S10). */
    List<HUContentLine> getContent(UUID huId);

    /** Ocupación (peso, volumen) de la HU calculada desde su stock real (D4/S13). */
    HUOccupancy getOccupancy(UUID huId);
}
