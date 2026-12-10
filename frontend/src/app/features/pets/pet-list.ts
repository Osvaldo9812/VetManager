import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { catchError, of, startWith, Subject, switchMap } from 'rxjs';
import { ApiFailure } from '../../models/api';
import { PetOption, PetPage, PetState } from '../../models/pet';
import { AuthService } from '../../services/auth-service';
import { PetApi } from '../../services/pet-api';
import { StatusLabel } from '../../shared/status-label';
import { PetOwnerPicker } from './pet-owner-picker';

@Component({
  imports: [ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    RouterLink, StatusLabel, PetOwnerPicker],
  styleUrl: '../owners/owner-page.scss',
  template: `
    <header class="heading"><div><h1>Mascotas</h1><p>Busca pacientes por nombre, propietario o especie.</p></div>
      @if (auth.user()?.permissions?.includes('PETS_WRITE')) {
        <a mat-flat-button routerLink="/mascotas/nueva">Registrar mascota</a>
      }
    </header>
    <mat-card appearance="outlined" class="panel"><mat-card-content>
      <form [formGroup]="form" (ngSubmit)="apply()">
        <div class="fields">
          <mat-form-field appearance="outline"><mat-label>Nombre de la mascota</mat-label><input matInput formControlName="q" maxlength="120" /></mat-form-field>
          <mat-form-field appearance="outline"><mat-label>Especie</mat-label><mat-select formControlName="species">
            <mat-option value="">Todas</mat-option>
            @for (item of species(); track item.id) { <mat-option [value]="item.id">{{ item.name }}</mat-option> }
          </mat-select></mat-form-field>
          <mat-form-field appearance="outline"><mat-label>Estado</mat-label><mat-select formControlName="state">
            <mat-option value="ACTIVE">Activas</mat-option><mat-option value="ARCHIVED">Archivadas</mat-option><mat-option value="ALL">Todas</mat-option>
          </mat-select></mat-form-field>
        </div>
        @if (auth.user()?.permissions?.includes('PETS_READ')) {
          <vet-pet-owner-picker [owner]="owner()" (ownerChange)="owner.set($event)" />
        }
        <div class="actions"><button mat-flat-button type="submit">Buscar</button>
          <button mat-button type="button" (click)="clear()">Limpiar filtros</button></div>
      </form>
    </mat-card-content></mat-card>
    @if (error()) { <p role="alert" class="error">{{ error() }}</p> }
    @if (busy()) { <p role="status">Cargando mascotas…</p> }
    @else if (results(); as result) {
      <mat-card appearance="outlined" class="panel"><mat-card-content>
        <h2 id="pet-results">Resultados</h2><p role="status">{{ result.total }} mascotas</p>
        @if (result.items.length) {
          <div class="table-region" role="region" aria-labelledby="pet-results" tabindex="0"><table aria-labelledby="pet-results">
            <thead><tr><th scope="col">Paciente</th><th scope="col">Especie</th><th scope="col">Responsable</th><th scope="col">Estado</th></tr></thead>
            <tbody>@for (pet of result.items; track pet.id) {
              <tr><th scope="row"><a [routerLink]="['/mascotas', pet.id]">{{ pet.name }}</a><small>{{ pet.code }}</small></th>
                <td>{{ pet.species.name }}</td><td>{{ pet.owner?.name || 'Pendiente de asignar' }}</td>
                <td><vet-status-label [tone]="pet.active ? 'success' : 'neutral'">{{ pet.active ? 'Activa' : 'Archivada' }}</vet-status-label></td></tr>
            }</tbody>
          </table></div>
        } @else { <p>Sin mascotas para los filtros seleccionados.</p> }
        <div class="actions">
          <button mat-button type="button" [disabled]="result.page === 0" (click)="search(result.page - 1)">Anterior</button>
          <span>Página {{ result.page + 1 }}</span>
          <button mat-button type="button" [disabled]="(result.page + 1) * result.size >= result.total" (click)="search(result.page + 1)">Siguiente</button>
        </div>
      </mat-card-content></mat-card>
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PetList {
  private readonly api = inject(PetApi);
  protected readonly auth = inject(AuthService);
  readonly species = signal<readonly PetOption[]>([]);
  readonly owner = signal<PetOption | null>(null);
  readonly results = signal<PetPage | null>(null);
  readonly error = signal('');
  readonly busy = signal(true);
  readonly form = inject(NonNullableFormBuilder).group({ q: [''], species: [''], state: ['ACTIVE' as PetState] });
  private readonly requests = new Subject<number>();
  private criteria = { q: '', species: '', state: 'ACTIVE' as PetState, ownerId: undefined as string | undefined };

  constructor() {
    this.api.species().pipe(takeUntilDestroyed()).subscribe({
      next: value => this.species.set(value),
      error: () => this.error.set('No se pudo cargar el catálogo de especies.'),
    });
    this.requests.pipe(startWith(0), switchMap(page => {
      this.busy.set(true);
      this.error.set('');
      const { q, state, species, ownerId } = this.criteria;
      return this.api.list(q, state, page, species, ownerId).pipe(catchError((failure: ApiFailure) => {
        this.error.set(failure.message || 'No se pudo cargar el listado.');
        return of(null);
      }));
    }), takeUntilDestroyed()).subscribe(value => { this.results.set(value); this.busy.set(false); });
  }

  search(page: number): void {
    this.requests.next(page);
  }

  apply(): void {
    const { q, state, species } = this.form.getRawValue();
    this.criteria = { q: q.trim(), state, species, ownerId: this.owner()?.id };
    this.requests.next(0);
  }

  clear(): void {
    this.form.reset();
    this.owner.set(null);
    this.apply();
  }
}
