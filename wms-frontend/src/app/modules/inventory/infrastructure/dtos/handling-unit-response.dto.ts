export interface HUContentLineResponseDto {
  productSku: string;
  lotId: string;
  quantity: number;
}

export interface HandlingUnitResponseDto {
  huId: string;
  lpn: string;
  warehouseId: string;
  currentLocationCode: string | null;
  status: 'RECEIVING' | 'STORED' | 'PICKING' | 'DISPATCHED' | 'BLOCKED';
  tenantId: string;
  version: number;
  content: HUContentLineResponseDto[];
}
