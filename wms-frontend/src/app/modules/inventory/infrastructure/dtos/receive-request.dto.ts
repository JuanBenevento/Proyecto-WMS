export interface ReceiveRequestDto {
  productSku: string;
  quantity: number;
  unit?: 'KG' | 'UNIDADES' | 'CAJAS' | 'PALLETS';
  locationCode: string;
  batchNumber: string;
  expiryDate: string;
}