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

        recalculateTotals();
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

    public void consolidateLoad(InventoryItem newItem) {
        BigDecimal incomingWeight = newItem.calculateTotalWeight();
        BigDecimal incomingVolume = newItem.calculateTotalVolume();

        if (!hasSpaceFor(incomingWeight, incomingVolume)) {
            throw new LocationCapacityExceededException(
                    this.locationCode,
                    incomingWeight,
                    incomingVolume,
                    this.maxWeight,
                    this.maxVolume
            );
        }

        Optional<InventoryItem> existing = items.stream()
                .filter(i -> i.getProductSku().equals(newItem.getProductSku()) &&
                        i.getBatchNumber().equals(newItem.getBatchNumber()))
                .findFirst();

        if (existing.isPresent()) {
            existing.get().addQuantity(newItem.getQuantity());
        } else {
            items.add(newItem);
        }

        recalculateTotals();
    }

    public void releaseLoad(InventoryItem item) {
        boolean removed = this.items.removeIf(i -> i.getLpn().equals(item.getLpn()));

        if (removed) {
            recalculateTotals();
        }
    }

    // --- MÉTODOS PRIVADOS DE SOPORTE ---

    private boolean hasSpaceFor(BigDecimal extraWeight, BigDecimal extraVolume) {
        BigDecimal projectedWeight = this.currentWeight.add(extraWeight);
        BigDecimal projectedVolume = this.currentVolume.add(extraVolume);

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