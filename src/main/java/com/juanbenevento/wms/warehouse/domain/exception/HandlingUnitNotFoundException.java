package com.juanbenevento.wms.warehouse.domain.exception;

import com.juanbenevento.wms.shared.domain.exception.DomainException;

/**
 * S3/S15 — No existe una Handling Unit con ese LPN para el tenant del
 * contexto (fail-closed: un LPN de otro tenant no es visible).
 */
public class HandlingUnitNotFoundException extends DomainException {

    public HandlingUnitNotFoundException(String lpn) {
        super("No se encontró la unidad de manejo con LPN " + lpn);
    }
}
