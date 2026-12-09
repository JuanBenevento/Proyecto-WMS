import { ZoneType, LocationModel } from "../../models/location.model";
import { LocationType } from "../../models/location-type.model";

export interface CreateLocationCommand {
  locationCode: string;
  zoneType: ZoneType;
  locationType?: LocationType;
  physicalAddress?: string;
  maxWeight: number;
  maxVolume: number;
  warehouseId?: string;
}