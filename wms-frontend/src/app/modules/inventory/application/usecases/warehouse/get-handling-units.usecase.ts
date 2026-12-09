import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { HandlingUnitRepository } from '../../../domain/ports/repository/handling-unit.repository';
import { HandlingUnitModel } from '../../../domain/models/handling-unit.model';

@Injectable()
export class GetHandlingUnitsUseCase {
  constructor(private repo: HandlingUnitRepository) {}
  execute(warehouseId?: string): Observable<HandlingUnitModel[]> {
    return this.repo.getAll(warehouseId);
  }
}
