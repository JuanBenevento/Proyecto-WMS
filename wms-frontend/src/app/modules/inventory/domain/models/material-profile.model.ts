export type UnitOfMeasure = 'KG' | 'UNIDADES' | 'CAJAS' | 'PALLETS';

export interface MaterialProfileModel {
  sku: string;
  baseUnit: UnitOfMeasure;
  conversionFactors: Record<UnitOfMeasure, number>;
  lotMixingAllowed: boolean;
}
