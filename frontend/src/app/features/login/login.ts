import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, Router } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from '../../services/auth-service';
import { ApiFailure } from '../../models/api';

@Component({
  imports: [ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule],
  templateUrl: './login.html',
  styleUrl: './login.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Login {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  readonly pending = signal(false);
  readonly error = signal('');
  readonly form = inject(NonNullableFormBuilder).group({
    login: ['', [Validators.required, Validators.maxLength(80)]],
    password: ['', [Validators.required, Validators.maxLength(72)]],
  });

  submit(): void {
    if (this.form.invalid || this.pending()) {
      this.form.markAllAsTouched();
      return;
    }
    this.error.set('');
    this.pending.set(true);
    const { login, password } = this.form.getRawValue();
    this.form.controls.password.reset();
    this.auth.login(login.trim(), password).pipe(finalize(() => this.pending.set(false))).subscribe({
      next: () => {
        const target = this.route.snapshot.queryParamMap.get('returnUrl') ?? '';
        void this.router.navigateByUrl(/^\/(?![\/\\])/.test(target) && !target.startsWith('/login') ? target : '/inicio');
      },
      error: (failure: ApiFailure) => this.error.set(failure.status === 401
        ? 'El usuario o la contraseña no son válidos.'
        : failure.message || 'No se pudo iniciar sesión.'),
    });
  }
}
