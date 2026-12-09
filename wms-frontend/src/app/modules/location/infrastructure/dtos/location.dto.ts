export interface LocationDto {
  locationCode: string;
  aisle?: string;   
  column?: string;  
  level?: string;
  zoneType: string;
  locationType?: string;
  physicalAddress?: string;
  maxWeight: number;
  currentWeight: number;
  availableWeight: number;
  maxVolume: number;
  currentVolume: number;
  occupancyPercentage: number;
  items: any[]; 
}