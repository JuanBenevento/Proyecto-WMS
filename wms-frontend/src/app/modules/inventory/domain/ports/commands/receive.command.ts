export interface ReceiveCommand {
  productSku: string;
  quantity: number;
  unit?: 'KG' | 'UNIDADES' | 'CAJAS' | 'PALLETS';
  locationCode: string;
  batchNumber: string;
  expiryDate: string;
}