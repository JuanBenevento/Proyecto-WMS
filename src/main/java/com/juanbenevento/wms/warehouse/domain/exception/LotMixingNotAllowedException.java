package com.juanbenevento.wms.warehouse.domain.exception;

import com.juanbenevento.wms.shared.domain.exception.DomainException;

/**
 * S4/S11 — Política de mezcla de lotes: en el MVP la HU es homogénea también
 * por lote (un lote salvo política explícita por material, D2). La validación
 * vive en el dominio ({@code HandlingUnit.addContent}), no en el servicio.
 */
public class LotMixingNotAllowedException extends DomainException {

    public LotMixingNotAllowedException(String lpn, String existingLot, String incomingLot) {
        super(String.format(
                "La unidad de manejo %s ya contiene el lote %s y la política del material no permite "
                        + "mezclar lotes; se rechaza el lote %s.",
                lpn, existingLot, incomingLot));
    }
}
