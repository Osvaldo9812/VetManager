import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { catchError, finalize, of, switchMap } from 'rxjs';
import { ApiFailure } from '../../models/api';
import { BirthPrecision, PetOption, PetSex } from '../../models/pet';
import { PetApi } from '../../services/pet-api';
import { PetOwnerPicker } from './pet-owner-picker';
import { validBirth, validMicrochip, weightInput } from './pet-validation';

@Component({
  imports: [ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule,
    MatSelectModule, RouterLink, PetOwnerPicker],
  styleUrl: '../owners/owner-page.scss',
  templateUrl: './pet-form.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PetForm {
  private readonly api = inject(PetApi);
  private readonly router = inject(Router);
  readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id');
  readonly owner = signal<PetOption | null>(null);
  readonly species = signal<readonly PetOption[]>([]);
  readonly breeds = signal<readonly PetOption[]>([]);
  readonly ready = signal(!this.id);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly form = inject(NonNullableFormBuilder).group({
    name: ['', [Validators.required, Validators.maxLength(255)]],
    speciesId: ['', Validators.required], breedId: [''],
    sex: ['UNKNOWN' as PetSex], birthPrecision: ['DESCONOCIDA' as BirthPrecision], birthDate: [''],
    color: ['', Validators.maxLength(100)], microchip: ['', Validators.maxLength(15)],
    sterilized: [''], notes: ['', Validators.maxLength(2000)],
    kg: [''], measuredAt: [''], context: [''],
  });
  readonly birthPrecision = toSignal(this.form.controls.birthPrecision.valueChanges,
    { initialValue: this.form.controls.birthPrecision.value });

  constructor() {
    this.api.species().pipe(takeUntilDestroyed()).subscribe({
      next: data => this.species.set(data),
      error: () => this.error.set('No se pudo cargar el catálogo de especies.'),
    });
    this.form.controls.speciesId.valueChanges.pipe(switchMap(id => {
      this.breeds.set([]);
      return id ? this.api.breeds(id).pipe(catchError(() => {
        this.error.set('No se pudo cargar el catálogo de razas.');
        return of([]);
      })) : of([]);
    }), takeUntilDestroyed()).subscribe(data => this.breeds.set(data));
    if (this.id) {
      this.busy.set(true);
      this.api.get(this.id).pipe(takeUntilDestroyed(), finalize(() => this.busy.set(false))).subscribe({
        next: detail => {
          if (!detail.pet.active) {
            this.error.set('La mascota archivada es de solo lectura.');
            return;
          }
          this.owner.set(detail.pet.owner);
          this.form.patchValue({
            name: detail.pet.name, speciesId: detail.pet.species.id, breedId: detail.breed?.id ?? '',
            sex: detail.sex, birthDate: detail.birthDate ?? '', birthPrecision: detail.birthPrecision,
            color: detail.color ?? '', microchip: detail.microchip ?? '',
            sterilized: detail.sterilized == null ? '' : String(detail.sterilized), notes: detail.notes ?? '',
          });
          this.ready.set(true);
        },
        error: (failure: ApiFailure) => this.error.set(failure.message || 'No se pudo cargar la mascota.'),
      });
    }
  }

  submit(): void {
    if (this.busy() || !this.ready()) return;
    const fields = this.form.getRawValue();
    const owner = this.owner();
    const date = fields.birthPrecision === 'DESCONOCIDA' ? '' : fields.birthDate;
    if (this.form.invalid || !fields.name.trim() || !owner) {
      this.form.markAllAsTouched();
      this.error.set('Completa el nombre, la especie y el propietario responsable.');
      return;
    }
    if (!validMicrochip(fields.microchip) || !validBirth(date, fields.birthPrecision)) {
      this.error.set('Comprueba la fecha de nacimiento y que el microchip tenga 15 dígitos.');
      return;
    }
    const hasWeight = !this.id && !!(fields.kg || fields.measuredAt || fields.context);
    const weight = hasWeight ? weightInput(fields.kg, fields.measuredAt, fields.context) : null;
    if (hasWeight && !weight) {
      this.error.set('El peso inicial requiere kilogramos válidos, fecha de medición y contexto.');
      return;
    }
    this.error.set('');
    this.busy.set(true);
    this.api.save({
      name: fields.name.trim(), speciesId: fields.speciesId, breedId: fields.breedId || null,
      sex: fields.sex, birthDate: date || null, birthPrecision: fields.birthPrecision, color: fields.color,
      microchip: fields.microchip.trim(), sterilized: fields.sterilized ? fields.sterilized === 'true' : null,
      notes: fields.notes, ownerId: owner.id, initialWeight: weight,
    }, this.id).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: saved => { void this.router.navigate(['/mascotas', saved.id]); },
      error: (failure: ApiFailure) => this.error.set(failure.message || 'No se pudo guardar la mascota.'),
    });
  }
}
