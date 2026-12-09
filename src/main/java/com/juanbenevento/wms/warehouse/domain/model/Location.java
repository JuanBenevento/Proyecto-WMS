package com.juanbenevento.wms.warehouse.domain.model;

import com.juanbenevento.wms.inventory.domain.model.InventoryItem;
import com.juanbenevento.wms.shared.domain.exception.LocationCapacityExceededException;
import lombok.Getter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Getter
public class Location {
    private final String locationCode;
    private final String aisle;
    private final String column;
    private final String level;
    private final ZoneType zoneType;
    private final LocationType locationType;
    private final UUID warehouseId;
    private final String physicalAddress;
    private final BigDecimal maxWeight;
    private final BigDecimal maxVolume;
    private final List<InventoryItem> items;
    private BigDecimal currentWeight;
    private BigDecimal currentVolume;
    private final Long version;

    public Location(String locationCode,
                    String aisle, String column, String level,
                    ZoneType zoneType, BigDecimal maxWeight, BigDecimal maxVolume,
                    List<InventoryItem> items, Long version) {
        this(locationCode, aisle, column, level, zoneType,
                deriveLocationType(zoneType, aisle), null, null,
                maxWeight, maxVolume, items, version);
    }

    public Location(String locationCode,
                    String aisle, String column, String level,
                    ZoneType zoneType, LocationType locationType, UUID warehouseId, String physicalAddress,
                    BigDecimal maxWeight, BigDecimal maxVolume,
                    List<InventoryItem> items, Long version) {
        this(locationCode, aisle, column, level, zoneType, locationType, warehouseId, physicalAddress,
                maxWeight, maxVolume, items, null, null, version);
    }

    /**
     * D4 (warehouse-hu-location, Fase 2): reconstrucción con la ocupación
     * persistida. A diferencia del constructor anterior, NO recalcula los
     * totales desde los items hidratados (que pueden carecer de Product y
     * pondrían current_weight/current_volume a cero): la ocupación se
     * mantiene como delta transaccional.
     */
    public static Location fromRepository(String locationCode,
                                          String aisle, String column, String level,
                                          ZoneType zoneType, LocationType locationType, UUID warehouseId, String physicalAddress,
                                          BigDecimal maxWeight, BigDecimal maxVolume,
                                          List<InventoryItem> items,
                                          BigDecimal currentWeight, BigDecimal currentVolume, Long version) {
        Location location = new Location(locationCode, aisle, column, level, zoneType, locationType,
                warehouseId, physicalAddress, maxWeight, maxVolume, items, currentWeight, currentVolume, version);
        return location;
    }

    private Location(String locationCode,
                     String aisle, String column, String level,
                     ZoneType zoneType, LocationType locationType, UUID warehouseId, String physicalAddress,
                     BigDecimal maxWeight, BigDecimal maxVolume,
                     List<InventoryItem> items,
                     BigDecimal persistedWeight, BigDecimal persistedVolume, Long version) {
        this.locationCode = locationCode;
        this.aisle = aisle;
        this.column = column;
        this.level = level;
        this.zoneType = zoneType;
        this.locationType = (locationType != null) ? locationType : deriveLocationType(zoneType, aisle);
        this.warehouseId = warehouseId;
        this.physicalAddress = physicalAddress;
        this.maxWeight = maxWeight;
        this.maxVolume = maxVolume;
        this.items = (items != null) ? new ArrayList<>(items) : new ArrayList<>();
        this.version = version;

        if (persistedWeight != null && persistedVolume != null) {
            // D4: conservar la ocupación persistida (delta transaccional)
            this.currentWeight = persistedWeight;
            this.currentVolume = persistedVolume;
        } else {
            recalculateTotals();
        }
    }

    // --- FACTORY METHODS (DDD) ---
    public static Location createRackPosition(String code, String aisle, String col, String level,
                                              ZoneType zone, BigDecimal maxW, BigDecimal maxV) {
        return new Location(code, aisle, col, level, zone, maxW, maxV, new ArrayList<>(), null);
    }

    public static Location createOperationalArea(String code, ZoneType zone, BigDecimal maxW, BigDecimal maxV) {
        return new Location(code, null, null, "FLOOR", zone, maxW, maxV, new ArrayList<>(), null);
    }

    // --- LÓGICA DE NEGOCIO Y COMPORTAMIENTO ---

    public boolean isOperational() {
        return isOperationalZone(this.zoneType);
    }

    private static boolean isOperationalZone(ZoneType zone) {
        return zone == ZoneType.RECEIVING_AREA ||
                zone == ZoneType.DISPATCH_AREA ||
                zone == ZoneType.DOCK_DOOR ||
                zone == ZoneType.PICKING_AREA ||
                zone == ZoneType.YARD;
    }

    /**
     * Regla de default (D6): las áreas operativas son FLOOR; toda posición
     * de rack es SELECTIVE. PENETRABLE solo se asigna explícitamente.
     */
    public static LocationType deriveLocationType(ZoneType zone, String aisle) {
        if (zone == ZoneType.RECEIVING_AREA ||
                zone == ZoneType.DISPATCH_AREA ||
                zone == ZoneType.DOCK_DOOR ||
                zone == ZoneType.PICKING_AREA ||
                zone == ZoneType.YARD) {
            return LocationType.FLOOR;
        }
        return LocationType.SELECTIVE;
    }

    /**
     * Dirección física determinista: {warehouseCode}-{aisle}-{column}-{level}
     * (ej. "DEP-01-A-01-02-03"). Solo aplica a posiciones con coordenadas
     * completas; devuelve null si falta alguna.
     */
    public static String formatPhysicalAddress(String warehouseCode, String aisle, String column, String level) {
        if (warehouseCode == null || warehouseCode.isBlank()) return null;
        if (aisle == null || aisle.isBlank()) return null;
        if (column == null || column.isBlank()) return null;
        if (level == null || level.isBlank()) return null;
        return warehouseCode + "-" + aisle + "-" + column + "-" + level;
    }

    public boolean isStorage() {
        return !isOperational();
    }

    /**
     * Calcula el porcentaje de capacidad disponible basado en volumen.
     * @return porcentaje de volumen libre (0-100)
     */
    public double getAvailableCapacity() {
        if (maxVolume.compareTo(BigDecimal.ZERO) == 0) {
            return 0.0;
        }
        BigDecimal availableVolume = maxVolume.subtract(currentVolume);
        return availableVolume
                .divide(maxVolume, 2, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .doubleValue();
    }

    /**
     * D4 (S13): la carga entra como DELTA transaccional sobre la ocupación
     * persistida, validando capacidad; los items son registro de detalle y no
     * fuente de recálculo (un item hidratado sin Product daría cero).
     */
    public void consolidateLoad(InventoryItem newItem) {
        BigDecimal incomingWeight = newItem.calculateTotalWeight();
        BigDecimal incomingVolume = newItem.calculateTotalVolume();

        applyOccupancyDelta(incomingWeight, incomingVolume);

        Optional<InventoryItem> existing = items.stream()
                .filter(i -> i.getProductSku().equals(newItem.getProductSku()) &&
                        i.getBatchNumber().equals(newItem.getBatchNumber()))
                .findFirst();

        if (existing.isPresent()) {
            existing.get().addQuantity(newItem.getQuantity());
        } else {
            items.add(newItem);
        }
    }

    /**
     * D4 (S13): la salida es el delta inverso de {@link #consolidateLoad}.
     * La carga liberada es la del item que sale; no se recalcula desde los
     * items hidratados.
     */
    public void releaseLoad(InventoryItem item) {
        boolean removed = this.items.removeIf(i -> i.getLpn().equals(item.getLpn()));

        if (removed) {
            removeOccupancyDelta(item.calculateTotalWeight(), item.calculateTotalVolume());
        }
    }

    /**
     * D4/S13 — Suma un delta de ocupación validando capacidad (recepción,
     * destino de un movimiento de HU). Lanza
     * {@link LocationCapacityExceededException} sin mutar el estado.
     */
    public void applyOccupancyDelta(BigDecimal weightDelta, BigDecimal volumeDelta) {
        if (!hasSpaceFor(weightDelta, volumeDelta)) {
            throw new LocationCapacityExceededException(
                    this.locationCode,
                    weightDelta,
                    volumeDelta,
                    this.maxWeight,
                    this.maxVolume
            );
        }
        this.currentWeight = this.currentWeight.add(weightDelta != null ? weightDelta : BigDecimal.ZERO);
        this.currentVolume = this.currentVolume.add(volumeDelta != null ? volumeDelta : BigDecimal.ZERO);
    }

    /**
     * D4/S13 — Resta un delta de ocupación (origen de un movimiento de HU,
     * despachos). No valida capacidad (sacar carga siempre es posible).
     */
    public void removeOccupancyDelta(BigDecimal weightDelta, BigDecimal volumeDelta) {
        this.currentWeight = this.currentWeight.subtract(weightDelta != null ? weightDelta : BigDecimal.ZERO);
        this.currentVolume = this.currentVolume.subtract(volumeDelta != null ? volumeDelta : BigDecimal.ZERO);
    }

    // --- MÉTODOS PRIVADOS DE SOPORTE ---

    private boolean hasSpaceFor(BigDecimal extraWeight, BigDecimal extraVolume) {
        BigDecimal extraW = extraWeight != null ? extraWeight : BigDecimal.ZERO;
        BigDecimal extraV = extraVolume != null ? extraVolume : BigDecimal.ZERO;
        BigDecimal projectedWeight = this.currentWeight.add(extraW);
        BigDecimal projectedVolume = this.currentVolume.add(extraV);

        return projectedWeight.compareTo(this.maxWeight) <= 0 &&
                projectedVolume.compareTo(this.maxVolume) <= 0;
    }

    private void recalculateTotals() {
        this.currentWeight = items.stream()
                .map(InventoryItem::calculateTotalWeight)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        this.currentVolume = items.stream()
                .map(InventoryItem::calculateTotalVolume)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}