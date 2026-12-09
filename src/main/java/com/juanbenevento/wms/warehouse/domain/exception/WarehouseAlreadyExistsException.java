package com.juanbenevento.wms.warehouse.domain.exception;

import com.juanbenevento.wms.shared.domain.exception.DomainException;

public class WarehouseAlreadyExistsException extends DomainException {

    public WarehouseAlreadyExistsException(String code) {
        super("Ya existe un depósito con el código " + code + " para este tenant.");
    }
}
