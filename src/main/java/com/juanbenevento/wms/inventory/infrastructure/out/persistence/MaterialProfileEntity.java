package com.juanbenevento.wms.inventory.infrastructure.out.persistence;

import com.juanbenevento.wms.inventory.domain.model.MaterialProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * JPA entity para {@link MaterialProfile}. Mapping only: el dominio se mantiene
 * framework-free.
 */
@Entity
@Table(name = "material_profiles")
@Getter
@Setter
public class MaterialProfileEntity {

    @Id
    @Column(name = "product_sku", length = 100, nullable = false)
    private String productSku;

    @Enumerated(EnumType.STRING)
    @Column(name = "base_unit", length = 20, nullable = false)
    private MaterialProfile.UnitOfMeasure baseUnit;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conversion_factors", columnDefinition = "jsonb", nullable = false)
    private Map<String, BigDecimal> conversionFactors;

    @Column(name = "lot_mixing_allowed", nullable = false)
    private boolean lotMixingAllowed;

    public static MaterialProfileEntity from(MaterialProfile profile) {
        MaterialProfileEntity entity = new MaterialProfileEntity();
        entity.setProductSku(profile.getSku());
        entity.setBaseUnit(profile.getBaseUnit());
        Map<String, BigDecimal> stored = new HashMap<>();
        profile.getConversionFactors().forEach((unit, factor) ->
                stored.put(unit.name(), factor));
        entity.setConversionFactors(stored);
        entity.setLotMixingAllowed(profile.isLotMixingAllowed());
        return entity;
    }

    public MaterialProfile toDomain() {
        Map<MaterialProfile.UnitOfMeasure, BigDecimal> factors = new EnumMap<>(MaterialProfile.UnitOfMeasure.class);
        conversionFactors.forEach((unitName, factor) ->
                factors.put(MaterialProfile.UnitOfMeasure.valueOf(unitName), factor));
        return MaterialProfile.reconstitute(productSku, baseUnit, factors, lotMixingAllowed);
    }
}
