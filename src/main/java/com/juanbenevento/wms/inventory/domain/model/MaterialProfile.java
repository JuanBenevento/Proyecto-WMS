package com.juanbenevento.wms.inventory.domain.model;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Perfil de material de un SKU: unidad de medida base, factores de conversión
 * hacia esa unidad y política de mezcla de lotes (D2, S6 — warehouse-hu-location,
 * Fase 3).
 *
 * <p>Framework-free: sin anotaciones de persistencia. Los conversores permiten
 * recibir mercadería en cualquiera de las unidades soportadas (kg, unidades,
 * cajas, pallets) y operar siempre en la unidad base del perfil.
 */
public class MaterialProfile {

    public enum UnitOfMeasure {
        KG, UNIDADES, CAJAS, PALLETS
    }

    private final String sku;
    private final UnitOfMeasure baseUnit;
    private final Map<UnitOfMeasure, BigDecimal> conversionFactors; // 1 unidad de 'key' = factor unidades base
    private final boolean lotMixingAllowed;

    private MaterialProfile(String sku, UnitOfMeasure baseUnit,
                            Map<UnitOfMeasure, BigDecimal> conversionFactors, boolean lotMixingAllowed) {
        this.sku = sku;
        this.baseUnit = baseUnit;
        this.conversionFactors = Map.copyOf(conversionFactors);
        this.lotMixingAllowed = lotMixingAllowed;
    }

    /**
     * Crea un perfil validando que existe el factor de la unidad base sobre sí misma (1.0).
     */
    public static MaterialProfile create(String sku, UnitOfMeasure baseUnit,
                                         Map<UnitOfMeasure, BigDecimal> conversionFactors,
                                         boolean lotMixingAllowed) {
        Objects.requireNonNull(sku, "El SKU es requerido");
        Objects.requireNonNull(baseUnit, "La unidad de medida base es requerida");
        Objects.requireNonNull(conversionFactors, "Los factores de conversión son requeridos");
        BigDecimal baseFactor = conversionFactors.get(baseUnit);
        if (baseFactor == null || baseFactor.compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalArgumentException("Falta el factor de conversión 1.0 de la unidad base (" + baseUnit + ")");
        }
        conversionFactors.values().forEach(f -> {
            if (f == null || f.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Los factores de conversión deben ser positivos");
            }
        });
        return new MaterialProfile(sku, baseUnit, conversionFactors, lotMixingAllowed);
    }

    /**
     * Perfil por defecto para SKUs sin configuración explícita: unidad base
     * UNIDADES, factor 1:1 y sin mezcla de lotes (MVP homogéneo).
     */
    public static MaterialProfile defaultProfile(String sku) {
        Map<UnitOfMeasure, BigDecimal> factors = new EnumMap<>(UnitOfMeasure.class);
        factors.put(UnitOfMeasure.UNIDADES, BigDecimal.ONE);
        return reconstitute(sku, UnitOfMeasure.UNIDADES, factors, false);
    }

    /**
     * Reconstitución desde persistencia (sin validaciones de negocio).
     */
    public static MaterialProfile reconstitute(String sku, UnitOfMeasure baseUnit,
                                               Map<UnitOfMeasure, BigDecimal> conversionFactors,
                                               boolean lotMixingAllowed) {
        Objects.requireNonNull(sku, "El SKU es requerido");
        Objects.requireNonNull(baseUnit, "La unidad de medida base es requerida");
        Objects.requireNonNull(conversionFactors, "Los factores de conversión son requeridos");
        return new MaterialProfile(sku, baseUnit, conversionFactors, lotMixingAllowed);
    }

    public String getSku() {
        return sku;
    }

    public UnitOfMeasure getBaseUnit() {
        return baseUnit;
    }

    public Map<UnitOfMeasure, BigDecimal> getConversionFactors() {
        return conversionFactors;
    }

    public boolean isLotMixingAllowed() {
        return lotMixingAllowed;
    }

    /**
     * Convierte {@code quantity} expresada en {@code unit} a la unidad base del
     * perfil. Lanza si no hay factor configurado para esa unidad.
     */
    public BigDecimal toBaseUnit(BigDecimal quantity, UnitOfMeasure unit) {
        Objects.requireNonNull(quantity, "La cantidad es requerida");
        Objects.requireNonNull(unit, "La unidad de medida es requerida");
        BigDecimal factor = conversionFactors.get(unit);
        if (factor == null) {
            throw new IllegalArgumentException(
                    "No hay factor de conversión configurado para " + unit + " en el perfil de " + sku);
        }
        return quantity.multiply(factor);
    }
}
