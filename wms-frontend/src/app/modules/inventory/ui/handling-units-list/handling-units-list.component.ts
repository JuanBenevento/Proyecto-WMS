import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { GetHandlingUnitsUseCase } from '../../application/usecases/warehouse/get-handling-units.usecase';
import { HandlingUnitModel } from '../../domain/models/handling-unit.model';
import Swal from 'sweetalert2';

@Component({
  selector: 'app-handling-units-list',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './handling-units-list.component.html'
})
export class HandlingUnitsListComponent implements OnInit {
  private useCase = inject(GetHandlingUnitsUseCase);

  units: HandlingUnitModel[] = [];
  filteredUnits: HandlingUnitModel[] = [];
  warehouseFilter: string | undefined = undefined;
  isLoading = false;

  ngOnInit(): void {
    this.loadData();
  }

  loadData(): void {
    this.isLoading = true;
    this.useCase.execute(this.warehouseFilter).subscribe({
      next: (data) => {
        this.units = data;
        this.filteredUnits = data;
        this.isLoading = false;
      },
      error: () => {
        this.isLoading = false;
        Swal.fire('Error', 'No se pudieron cargar las unidades de manejo.', 'error');
      }
    });
  }

  onWarehouseFilterChange(): void {
    this.loadData();
  }

  statusBadgeClass(status: string): string {
    switch (status) {
      case 'STORED': return 'bg-green-100 text-green-800';
      case 'RECEIVING': return 'bg-yellow-100 text-yellow-800';
      case 'PICKING': return 'bg-blue-100 text-blue-800';
      case 'DISPATCHED': return 'bg-indigo-100 text-indigo-800';
      case 'BLOCKED': return 'bg-red-100 text-red-800';
      default: return 'bg-gray-100 text-gray-600';
    }
  }
}
