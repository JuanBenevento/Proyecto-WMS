package com.juanbenevento.wms.inventory.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MaterialProfileTest {

    @Test
    void convierteACantidadBaseUsandoElFactorConfigurado() {
        Map<MaterialProfile.UnitOfMeasure, BigDecimal> factors = new EnumMap<>(MaterialProfile.UnitOfMeasure.class);
        factors.put(MaterialProfile.UnitOfMeasure.KG, BigDecimal.ONE);
        factors.put(MaterialProfile.UnitOfMeasure.CAJAS, new BigDecimal("0.1")); // 1 caja = 0.1 kg
        factors.put(MaterialProfile.UnitOfMeasure.UNIDADES, new BigDecimal("0.05")); // 1 unidad = 0.05 kg

        MaterialProfile profile = MaterialProfile.create("SKU-001", MaterialProfile.UnitOfMeasure.KG, factors, false);

        assertThat(profile.toBaseUnit(new BigDecimal("10"), MaterialProfile.UnitOfMeasure.CAJAS))
                .isEqualByComparingTo(BigDecimal.ONE); // 10 cajas = 1 kg
        assertThat(profile.toBaseUnit(new BigDecimal("20"), MaterialProfile.UnitOfMeasure.UNIDADES))
                .isEqualByComparingTo(BigDecimal.ONE); // 20 unidades = 1 kg
        assertThat(profile.toBaseUnit(new BigDecimal("3.5"), MaterialProfile.UnitOfMeasure.KG))
                .isEqualByComparingTo(new BigDecimal("3.5"));
    }

    @Test
    void rechazaFaltaDeFactorDeConversion() {
        Map<MaterialProfile.UnitOfMeasure, BigDecimal> factors = new EnumMap<>(MaterialProfile.UnitOfMeasure.class);
        factors.put(MaterialProfile.UnitOfMeasure.KG, BigDecimal.ONE);

        MaterialProfile profile = MaterialProfile.create("SKU-002", MaterialProfile.UnitOfMeasure.KG, factors, false);

        assertThatThrownBy(() -> profile.toBaseUnit(BigDecimal.TEN, MaterialProfile.UnitOfMeasure.CAJAS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CAJAS");
    }

    @Test
    void rechazaSinFactorDeUnidadBase() {
        Map<MaterialProfile.UnitOfMeasure, BigDecimal> factors = new EnumMap<>(MaterialProfile.UnitOfMeasure.class);
        factors.put(MaterialProfile.UnitOfMeasure.CAJAS, new BigDecimal("0.1"));

        assertThatThrownBy(() -> MaterialProfile.create("SKU-003", MaterialProfile.UnitOfMeasure.KG, factors, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("KG");
    }

    @Test
    void rechazaFactoresNoPositivos() {
        Map<MaterialProfile.UnitOfMeasure, BigDecimal> factors = new EnumMap<>(MaterialProfile.UnitOfMeasure.class);
        factors.put(MaterialProfile.UnitOfMeasure.KG, BigDecimal.ONE);
        factors.put(MaterialProfile.UnitOfMeasure.CAJAS, BigDecimal.ZERO);

        assertThatThrownBy(() -> MaterialProfile.create("SKU-004", MaterialProfile.UnitOfMeasure.KG, factors, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positivos");
    }

    @Test
    void perfilPorDefectoEsUnidadesConFactorUnoYSinMezclaDeLotes() {
        MaterialProfile profile = MaterialProfile.defaultProfile("SKU-005");

        assertThat(profile.getSku()).isEqualTo("SKU-005");
        assertThat(profile.getBaseUnit()).isEqualTo(MaterialProfile.UnitOfMeasure.UNIDADES);
        assertThat(profile.getConversionFactors()).containsEntry(MaterialProfile.UnitOfMeasure.UNIDADES, BigDecimal.ONE);
        assertThat(profile.isLotMixingAllowed()).isFalse();
        assertThat(profile.toBaseUnit(new BigDecimal("7"), MaterialProfile.UnitOfMeasure.UNIDADES))
                .isEqualByComparingTo(BigDecimal.valueOf(7));
    }
}
