import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { catchError, of, switchMap, tap } from 'rxjs';
import { ApiFailure } from '../../models/api';
import { OwnerPage, OwnerState } from '../../models/owner';
import { AuthService } from '../../services/auth-service';
import { OwnerService } from '../../services/owner-service';
import { StatusLabel } from '../../shared/status-label';
import { initialOwnerFilters, OwnerListState } from './owner-list-state';

@Component({
  imports: [DatePipe, ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule,
    MatInputModule, MatSelectModule, RouterLink, StatusLabel],
  templateUrl: './owner-list.html',
  styleUrl: './owner-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerList {
  private readonly state = inject(OwnerListState);
  private readonly api = inject(OwnerService);
  private readonly auth = inject(AuthService);
  readonly canWrite = computed(() => !!this.auth.user()?.permissions.includes('OWNERS_WRITE'));
  readonly results = signal<OwnerPage | null>(null);
  readonly busy = signal(true);
  readonly error = signal('');
  readonly form = inject(NonNullableFormBuilder).group({
    q: ['', Validators.maxLength(120)],
    state: ['ACTIVE' as OwnerState],
    registeredFrom: [''],
    registeredTo: [''],
  });

  constructor() {
    toObservable(this.state.filters).pipe(
      switchMap(filters => {
        this.form.setValue({ q: filters.q, state: filters.state,
          registeredFrom: filters.registeredFrom, registeredTo: filters.registeredTo }, { emitEvent: false });
        this.busy.set(true);
        this.error.set('');
        return this.api.list(filters).pipe(catchError((failure: ApiFailure) => {
          this.error.set(failure.message || 'No se pudieron cargar los propietarios.');
          return of(null);
        }));
      }),
      tap(result => { this.results.set(result); this.busy.set(false); }),
      takeUntilDestroyed(),
    ).subscribe();
  }

  search(): void {
    if (this.form.invalid) return;
    const values = this.form.getRawValue();
    if (values.registeredFrom && values.registeredTo && values.registeredFrom > values.registeredTo) {
      this.error.set('La fecha final debe ser igual o posterior a la inicial.');
      return;
    }
    this.state.set({ ...values, q: values.q.trim(), page: 0 });
  }

  clear(): void {
    this.state.set({ ...initialOwnerFilters });
  }

  goTo(page: number): void {
    this.state.set({ ...this.state.filters(), page });
  }
}
