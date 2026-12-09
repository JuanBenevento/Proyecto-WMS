import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { HandlingUnitRepository } from '../../../domain/ports/repository/handling-unit.repository';
import { HandlingUnitModel } from '../../../domain/models/handling-unit.model';
import { MoveHandlingUnitCommand } from '../../../domain/ports/commands/move-handling-unit.command';

@Injectable()
export class MoveHandlingUnitUseCase {
  constructor(private repo: HandlingUnitRepository) {}
  execute(command: MoveHandlingUnitCommand): Observable<HandlingUnitModel> {
    return this.repo.move(command);
  }
}
