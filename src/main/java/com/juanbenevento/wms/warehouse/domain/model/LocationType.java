package com.juanbenevento.wms.warehouse.domain.model;

/**
 * Tipo de ubicación — condición de la GEOMETRÍA de almacenamiento.
 *
 * <p>Independiente de {@link ZoneType}, que conserva su rol como condición
 * ambiental u operativa (DRY_STORAGE, COLD_STORAGE, RECEIVING_AREA, …).
 * Una ubicación SELECTIVE puede estar en zona DRY_STORAGE o COLD_STORAGE;
 * una playa operativa es siempre FLOOR.
 */
public enum LocationType {
    /** Posición de rack selectivo (una por coordenada aisle-column-level). */
    SELECTIVE,
    /** Rack penetrable / drive-in: varias HU en profundidad por coordenada. */
    PENETRABLE,
    /** Área de piso / playa operativa, sin estructura de rack. */
    FLOOR
}
