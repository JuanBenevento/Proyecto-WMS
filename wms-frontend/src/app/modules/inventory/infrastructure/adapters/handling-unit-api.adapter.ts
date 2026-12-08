import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { HandlingUnitRepository } from '../../domain/ports/repository/handling-unit.repository';
import { HandlingUnitModel } from '../../domain/models/handling-unit.model';
import { MoveHandlingUnitCommand } from '../../domain/ports/commands/move-handling-unit.command';
import { HandlingUnitResponseDto } from '../dtos/handling-unit-response.dto';
import { environment } from '../../../../../environments/environment';

@Injectable()
export class HandlingUnitApiAdapter extends HandlingUnitRepository {

  private readonly HU_URL = `${environment.apiUrl}/handling-units`;

  constructor(private http: HttpClient) {
    super();
  }

  getAll(warehouseId?: string): Observable<HandlingUnitModel[]> {
    let params = new HttpParams();
    if (warehouseId) {
      params = params.set('warehouse', warehouseId);
    }
    return this.http.get<HandlingUnitResponseDto[]>(this.HU_URL, { params }).pipe(
      map(dtos => dtos.map(dto => HandlingUnitMapper.toDomain(dto)))
    );
  }

  getByLpn(lpn: string): Observable<HandlingUnitModel> {
    return this.http.get<HandlingUnitResponseDto>(`${this.HU_URL}/${lpn}`).pipe(
      map(dto => HandlingUnitMapper.toDomain(dto))
    );
  }

  move(command: MoveHandlingUnitCommand): Observable<HandlingUnitModel> {
    const body = { targetLocationCode: command.targetLocationCode };
    return this.http.post<HandlingUnitResponseDto>(
      `${this.HU_URL}/${command.lpn}/move`,
      body
    ).pipe(
      map(dto => HandlingUnitMapper.toDomain(dto))
    );
  }
}

class HandlingUnitMapper {
  static toDomain(dto: HandlingUnitResponseDto): HandlingUnitModel {
    return {
      huId: dto.huId,
      lpn: dto.lpn,
      warehouseId: dto.warehouseId,
      currentLocationCode: dto.currentLocationCode,
      status: dto.status as HandlingUnitModel['status'],
      content: dto.content.map(line => ({
        productSku: line.productSku,
        lotId: line.lotId,
        quantity: line.quantity
      }))
    };
  }
}
