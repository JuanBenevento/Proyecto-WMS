-- warehouse-hu-location Fase 3 (S6): perfiles de material con unidad de medida y conversiones
CREATE TABLE material_profiles (
    product_sku VARCHAR(100) NOT NULL,
    base_unit VARCHAR(20) NOT NULL,
    conversion_factors JSONB NOT NULL DEFAULT '{}'::jsonb,
    lot_mixing_allowed BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_material_profiles PRIMARY KEY (product_sku)
);

COMMENT ON TABLE material_profiles IS 'Perfil de medida y conversiones por SKU de producto (warehouse-hu-location, Fase 3)';
COMMENT ON COLUMN material_profiles.base_unit IS 'Unidad de medida base del perfil (KG, UNIDADES, CAJAS, PALLETS)';
COMMENT ON COLUMN material_profiles.conversion_factors IS 'Factor de conversion de cada unidad hacia la unidad base, keyed por nombre de unidad';
COMMENT ON COLUMN material_profiles.lot_mixing_allowed IS 'Si true, una HU puede mezclar lotes del mismo material (perfil lo permite)';
