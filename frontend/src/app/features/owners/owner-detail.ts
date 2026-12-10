import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { finalize, switchMap, tap } from 'rxjs';
import { ApiFailure } from '../../models/api';
import { OwnerDetail as OwnerRecord } from '../../models/owner';
import { AuthService } from '../../services/auth-service';
import { OwnerService } from '../../services/owner-service';
import { StatusLabel } from '../../shared/status-label';

@Component({
  imports: [DatePipe, MatButtonModule, MatCardModule, RouterLink, StatusLabel],
  templateUrl: './owner-detail.html',
  styleUrl: './owner-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OwnerDetail {
  private readonly api = inject(OwnerService);
  private readonly auth = inject(AuthService);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;
  readonly details = signal<OwnerRecord | null>(null);
  readonly busy = signal(true);
  readonly error = signal('');
  readonly confirmation = signal(false);
  readonly canWrite = computed(() => !!this.auth.user()?.permissions.includes('OWNERS_WRITE'));
  readonly canArchive = computed(() => !!this.auth.user()?.permissions.includes('OWNERS_ARCHIVE'));
  readonly hasActivePets = computed(() => this.details()?.pets.some(link => link.until === null) ?? false);

  constructor() {
    this.api.get(this.id).pipe(takeUntilDestroyed(), finalize(() => this.busy.set(false))).subscribe({
      next: value => this.details.set(value),
      error: (failure: ApiFailure) => this.error.set(failure.message || 'No se pudo abrir el propietario.'),
    });
  }

  archive(): void {
    if (!this.confirmation() || this.busy()) return;
    this.error.set('');
    this.busy.set(true);
    this.api.archive(this.id).pipe(
      tap(() => this.confirmation.set(false)),
      switchMap(() => this.api.get(this.id)),
      finalize(() => this.busy.set(false)),
    ).subscribe({
      next: value => this.details.set(value),
      error: (failure: ApiFailure) => this.error.set(failure.message || 'No se pudo archivar.'),
    });
  }
}
