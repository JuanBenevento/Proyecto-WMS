package com.juanbenevento.wms.warehouse.domain.exception;

import com.juanbenevento.wms.shared.domain.exception.DomainException;

/**
 * S4/S11 — Se intentó mezclar dos materiales distintos dentro de la misma
 * Handling Unit. Ninguna HU mezcla materiales.
 */
public class HomogeneityViolationException extends DomainException {

    public HomogeneityViolationException(String lpn, String existingMaterial, String incomingMaterial) {
        super(String.format(
                "Violación de homogeneidad: la unidad de manejo %s contiene el material %s y no puede "
                        + "mezclarse con el material %s. Ninguna HU mezcla materiales.",
                lpn, existingMaterial, incomingMaterial));
    }
}
