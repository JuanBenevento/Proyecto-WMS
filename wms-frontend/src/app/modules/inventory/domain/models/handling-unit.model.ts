export interface HandlingUnitModel {
  huId: string;
  lpn: string;
  warehouseId: string;
  currentLocationCode: string | null;
  status: 'RECEIVING' | 'STORED' | 'PICKING' | 'DISPATCHED' | 'BLOCKED';
  content: HUContentLine[];
}

export interface HUContentLine {
  productSku: string;
  lotId: string;
  quantity: number;
}
