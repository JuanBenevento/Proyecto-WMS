import { Observable } from 'rxjs';
import { HandlingUnitModel } from '../../models/handling-unit.model';
import { MoveHandlingUnitCommand } from '../commands/move-handling-unit.command';

export abstract class HandlingUnitRepository {
  abstract getAll(warehouseId?: string): Observable<HandlingUnitModel[]>;
  abstract getByLpn(lpn: string): Observable<HandlingUnitModel>;
  abstract move(command: MoveHandlingUnitCommand): Observable<HandlingUnitModel>;
}
