import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { ApiFailure } from '../../models/api';
import { OwnerService } from '../../services/owner-service';
import { emergencyPair, nonBlank, ownerPhone } from './owner-validation';

@Component({
  imports: [ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule, RouterLink],
  templateUrl: './owner-form.html',
  styleUrl: './owner-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerForm {
  private readonly api = inject(OwnerService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly id = this.route.snapshot.paramMap.get('id');
  readonly busy = signal(false);
  readonly ready = signal(!this.id);
  readonly error = signal('');
  readonly duplicate = signal(false);
  readonly form = inject(NonNullableFormBuilder).group({
    firstName: ['', [nonBlank, Validators.maxLength(120)]],
    lastName: ['', [nonBlank, Validators.maxLength(160)]],
    phone: ['', [ownerPhone, Validators.maxLength(40)]],
    email: ['', [Validators.email, Validators.maxLength(254)]],
    address: ['', Validators.maxLength(255)],
    emergencyName: ['', Validators.maxLength(160)],
    emergencyPhone: ['', [ownerPhone, Validators.maxLength(40)]],
  }, { validators: emergencyPair });

  constructor() {
    this.form.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => {
      this.duplicate.set(false);
      this.error.set('');
    });
    if (!this.id) return;
    this.busy.set(true);
    this.api.get(this.id).pipe(takeUntilDestroyed(), finalize(() => this.busy.set(false))).subscribe({
      next: detail => {
        if (!detail.owner.active) {
          this.error.set('El propietario archivado es de solo lectura.');
          return;
        }
        this.form.setValue({
          firstName: detail.owner.firstName, lastName: detail.owner.lastName, phone: detail.owner.phone ?? '',
          email: detail.owner.email ?? '', address: detail.address ?? '', emergencyName: detail.emergencyName ?? '',
          emergencyPhone: detail.emergencyPhone ?? '',
        });
        this.ready.set(true);
      },
      error: (failure: ApiFailure) => this.error.set(failure.message || 'No se pudo cargar el propietario.'),
    });
  }

  submit(confirmDuplicate = false): void {
    if (this.busy() || !this.ready() || (confirmDuplicate && !this.duplicate())) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const values = this.form.getRawValue();
    this.error.set('');
    this.busy.set(true);
    this.api.save({
      firstName: values.firstName.trim(), lastName: values.lastName.trim(), phone: values.phone.trim(),
      email: values.email.trim(), address: values.address.trim(), emergencyName: values.emergencyName.trim(),
      emergencyPhone: values.emergencyPhone.trim(), confirmDuplicate,
    }, this.id ?? undefined).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: owner => {
        void this.router.navigate(['/propietarios', owner.id]);
      },
      error: (failure: ApiFailure) => {
        this.duplicate.set(failure.code === 'POSIBLE_DUPLICADO');
        this.error.set(failure.message || 'No se pudo guardar el propietario.');
      },
    });
  }
}
