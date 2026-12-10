import { Component, ChangeDetectionStrategy, inject, input, model, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { catchError, debounceTime, of, startWith, switchMap } from 'rxjs';
import { PetOption } from '../../models/pet';
import { PetApi } from '../../services/pet-api';

@Component({
  selector: 'vet-pet-owner-picker',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  template: `
    <mat-form-field appearance="outline">
      <mat-label>Buscar propietario por nombre</mat-label>
      <input matInput [formControl]="query" maxlength="120" />
    </mat-form-field>
    <mat-form-field appearance="outline">
      <mat-label>Propietario responsable</mat-label>
      <mat-select [value]="owner()?.id ?? ''" (selectionChange)="choose($event.value)">
        <mat-option value="">{{ required() ? 'Seleccionar propietario' : 'Todos los propietarios' }}</mat-option>
        @if (owner(); as selected) {
          @if (!options().some(hasSelected)) {
            <mat-option [value]="selected.id">{{ selected.name }} · #{{ selected.id }}</mat-option>
          }
        }
        @for (item of options(); track item.id) {
          <mat-option [value]="item.id">{{ item.name }} · #{{ item.id }}</mat-option>
        }
      </mat-select>
    </mat-form-field>
    @if (error()) { <p role="alert">No se pudieron cargar los propietarios.</p> }
  `,
  styles: `:host { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 230px), 1fr)); gap: 12px; } mat-form-field { width: 100%; }`,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PetOwnerPicker {
  private readonly api = inject(PetApi);
  readonly required = input(false);
  readonly owner = model<PetOption | null>(null);
  readonly query = new FormControl('', { nonNullable: true });
  readonly options = signal<readonly PetOption[]>([]);
  readonly error = signal(false);
  readonly hasSelected = (item: PetOption) => item.id === this.owner()?.id;

  constructor() {
    this.query.valueChanges.pipe(startWith(''), debounceTime(200), switchMap(value => {
      this.error.set(false);
      return this.api.owners(value.trim(), this.required()).pipe(catchError(() => {
        this.error.set(true);
        return of([]);
      }));
    }), takeUntilDestroyed()).subscribe(options => this.options.set(options));
  }

  choose(id: string): void {
    this.owner.set(this.options().find(item => item.id === id) ?? (id === this.owner()?.id ? this.owner() : null));
  }
}
