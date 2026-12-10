import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EMPTY, Observable, catchError, finalize, of, switchMap } from 'rxjs';
import { ApiFailure } from '../../models/api';
import { PetDetail as Patient, sexLabels } from '../../models/pet';
import { AuthService } from '../../services/auth-service';
import { PetApi } from '../../services/pet-api';
import { StatusLabel } from '../../shared/status-label';
import { weightInput } from './pet-validation';

@Component({
  imports: [DatePipe, ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule,
    MatInputModule, RouterLink, StatusLabel],
  styleUrls: ['../owners/owner-page.scss', './pet-detail.scss'],
  templateUrl: './pet-detail.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PetDetail {
  private readonly api = inject(PetApi);
  private readonly destroy = inject(DestroyRef);
  protected readonly auth = inject(AuthService);
  readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;
  readonly labels = sexLabels;
  readonly patient = signal<Patient | null>(null);
  readonly image = signal<string | null>(null);
  readonly file = signal<File | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly confirming = signal(false);
  readonly clinical = inject(NonNullableFormBuilder).group({ allergies: [''], chronicConditions: [''] });
  readonly weight = inject(NonNullableFormBuilder).group({ kg: [''], measuredAt: [''], context: [''] });

  constructor() {
    this.destroy.onDestroy(() => this.setPhoto(null));
    this.run(this.api.get(this.id));
  }

  can(permission: string): boolean {
    return this.auth.user()?.permissions.includes(permission) ?? false;
  }

  pick(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file.set(input.files?.[0] ?? null);
    input.value = '';
  }

  upload(): void {
    const file = this.file();
    if (!file || this.busy()) return;
    if (file.size > 2 * 1024 * 1024) {
      this.error.set('La fotografía debe pesar hasta 2 MiB.');
      return;
    }
    this.mutate(this.api.upload(this.id, file), () => this.file.set(null));
  }

  saveClinical(): void {
    if (this.busy()) return;
    const { allergies, chronicConditions } = this.clinical.getRawValue();
    this.mutate(this.api.clinical(this.id, { allergies, chronicConditions }));
  }

  addWeight(): void {
    if (this.busy()) return;
    const { kg, measuredAt, context } = this.weight.getRawValue();
    const input = weightInput(kg, measuredAt, context);
    if (!input) {
      this.error.set('Captura peso positivo en kilogramos, fecha válida y contexto.');
      return;
    }
    this.mutate(this.api.weigh(this.id, input), () => this.weight.reset());
  }

  archive(): void {
    if (!this.confirming() || this.busy()) return;
    this.mutate(this.api.archive(this.id), () => this.confirming.set(false));
  }

  private mutate(operation: Observable<unknown>, onSuccess?: () => void): void {
    this.run(operation.pipe(switchMap(() => {
      onSuccess?.();
      return this.api.get(this.id);
    })));
  }

  private run(operation: Observable<Patient>): void {
    this.busy.set(true);
    this.error.set('');
    operation.pipe(switchMap(patient => {
      this.patient.set(patient);
      this.clinical.reset({ allergies: patient.clinical?.allergies ?? '',
        chronicConditions: patient.clinical?.chronicConditions ?? '' });
      return patient.photo ? this.api.photo(this.id).pipe(catchError(() => {
        this.error.set('No se pudo cargar la fotografía.');
        return of(null);
      })) : of(null);
    }), catchError((failure: ApiFailure) => {
      this.error.set(failure.message || 'No se pudo completar la operación.');
      return EMPTY;
    }), takeUntilDestroyed(this.destroy), finalize(() => this.busy.set(false)))
      .subscribe(blob => this.setPhoto(blob));
  }

  private setPhoto(blob: Blob | null): void {
    const previous = this.image();
    if (previous) URL.revokeObjectURL(previous);
    this.image.set(blob ? URL.createObjectURL(blob) : null);
  }
}
