import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ReactiveFormsModule, FormBuilder, FormGroup, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { MoveHandlingUnitUseCase } from '../../application/usecases/warehouse/move-handling-unit.usecase';
import { GetHandlingUnitsUseCase } from '../../application/usecases/warehouse/get-handling-units.usecase';
import { HandlingUnitModel } from '../../domain/models/handling-unit.model';
import Swal from 'sweetalert2';

@Component({
  selector: 'app-handling-unit-move',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './handling-unit-move.component.html'
})
export class HandlingUnitMoveComponent implements OnInit {
  private fb = inject(FormBuilder);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private moveUseCase = inject(MoveHandlingUnitUseCase);
  private getUseCase = inject(GetHandlingUnitsUseCase);

  form: FormGroup = this.fb.group({
    targetLocationCode: ['', Validators.required],
    reason: ['']
  });

  hu: HandlingUnitModel | undefined = undefined;
  isLoading = false;
  lpn: string | undefined = undefined;

  ngOnInit(): void {
    this.lpn = this.route.snapshot.paramMap.get('lpn') ?? undefined;
    if (this.lpn) {
      this.loadHu(this.lpn!);
    }
  }

  loadHu(lpn: string): void {
    this.getUseCase.execute().subscribe({
      next: (units) => {
        this.hu = units.find(u => u.lpn === lpn);
        if (!this.hu) {
          Swal.fire('Atención', `LPN ${lpn} no encontrado.`, 'warning');
          this.router.navigate(['/inventory/handling-units']);
        }
      },
      error: () => Swal.fire('Error', 'No se pudo cargar la HU.', 'error')
    });
  }

  onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.isLoading = true;
    this.moveUseCase.execute({
      lpn: this.lpn!,
      targetLocationCode: this.form.get('targetLocationCode')!.value
    }).subscribe({
      next: (moved) => {
        this.isLoading = false;
        Swal.fire({
          icon: 'success',
          title: 'HU movida',
          text: `LPN ${moved.lpn} ahora en ${moved.currentLocationCode}`,
          timer: 2000,
          showConfirmButton: false
        });
        this.router.navigate(['/inventory/handling-units']);
      },
      error: () => {
        this.isLoading = false;
        Swal.fire('Error', 'No se pudo mover la HU. Verifique capacidad o bloqueos.', 'error');
      }
    });
  }
}
