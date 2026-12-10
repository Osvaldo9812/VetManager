import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { ApiFailure } from '../../models/api';
import { AgendaOption, ScheduleBlock, ScheduleWindow, VetSchedule } from '../../models/agenda';
import { AgendaApi } from '../../services/agenda-api';
import { AuthService } from '../../services/auth-service';

@Component({
  imports: [FormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule, RouterLink],
  styleUrl: './agenda.scss',
  template: `
    <header class="heading"><div><h1>Horarios veterinarios</h1>
      <p>Las franjas se interpretan en la zona de la clínica{{ zone() ? ' · ' + zone() : '' }}.</p></div>
      @if (auth.user()?.permissions?.includes('AGENDA_READ')) { <a mat-button routerLink="/agenda">Volver a agenda</a> }
    </header>
    @if (error()) { <p role="alert" class="error">{{ error() }}</p> }
    @if (saved()) { <p role="status">Horario guardado.</p> }
    <mat-card appearance="outlined" class="panel"><mat-card-content>
      <mat-form-field appearance="outline"><mat-label>Cuenta veterinaria</mat-label>
        <select matNativeControl [ngModel]="user()" (ngModelChange)="select($event)" [disabled]="busy()">
          <option value="">Selecciona una cuenta</option>
          @for (option of users(); track option.id) { <option [value]="option.id">{{ option.name }} · #{{ option.id }}</option> }
        </select>
      </mat-form-field>
      @if (!users().length && !busy()) { <p>Asigna el rol VETERINARIAN a una cuenta activa para configurar su horario.</p> }
      @if (busy()) { <p role="status">Procesando…</p> }
      @if (ready()) {
        <fieldset [disabled]="busy()">
          <h2>Horario semanal</h2><p>Agrega franjas por día. Dejar un día sin franjas lo mantiene cerrado.</p>
          @for (window of windows(); track $index; let i = $index) {
            <div class="fields">
              <mat-form-field appearance="outline"><mat-label>Día</mat-label><select matNativeControl
                [ngModel]="window.day" (ngModelChange)="editWindow(i, {day: +$event})">
                @for (label of weekdays; track label; let j = $index) { <option [value]="j + 1">{{ label }}</option> }
              </select></mat-form-field>
              <mat-form-field appearance="outline" floatLabel="always"><mat-label>Inicio</mat-label>
                <input matInput type="time" [ngModel]="window.start" (ngModelChange)="editWindow(i,{start:$event})" /></mat-form-field>
              <mat-form-field appearance="outline" floatLabel="always"><mat-label>Fin</mat-label>
                <input matInput type="time" [ngModel]="window.end" (ngModelChange)="editWindow(i,{end:$event})" /></mat-form-field>
              <button mat-button type="button" (click)="removeWindow(i)">Quitar franja</button>
            </div>
          }
          <div class="actions"><button mat-stroked-button type="button" (click)="addWindow()">Agregar franja</button></div>
          <h2>Bloqueos</h2><p>Registra descansos, permisos u otras excepciones en fechas específicas.</p>
          @for (block of blocks(); track $index; let i = $index) {
            <div class="fields">
              <mat-form-field appearance="outline" floatLabel="always"><mat-label>Fecha</mat-label>
                <input matInput type="date" [ngModel]="block.date" (ngModelChange)="editBlock(i,{date:$event})" /></mat-form-field>
              <mat-form-field appearance="outline" floatLabel="always"><mat-label>Inicio del bloqueo</mat-label>
                <input matInput type="time" [ngModel]="block.start" (ngModelChange)="editBlock(i,{start:$event})" /></mat-form-field>
              <mat-form-field appearance="outline" floatLabel="always"><mat-label>Fin del bloqueo</mat-label>
                <input matInput type="time" [ngModel]="block.end" (ngModelChange)="editBlock(i,{end:$event})" /></mat-form-field>
              <mat-form-field appearance="outline"><mat-label>Motivo del bloqueo</mat-label>
                <input matInput maxlength="255" [ngModel]="block.reason" (ngModelChange)="editBlock(i,{reason:$event})" /></mat-form-field>
              <button mat-button type="button" (click)="removeBlock(i)">Quitar bloqueo</button>
            </div>
          }
          <div class="actions"><button mat-stroked-button type="button" (click)="addBlock()">Agregar bloqueo</button>
            <button mat-flat-button type="button" (click)="save()">Guardar horario</button></div>
        </fieldset>
      }
    </mat-card-content></mat-card>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AgendaSettings {
  private readonly api = inject(AgendaApi);
  protected readonly auth = inject(AuthService);
  readonly user = signal('');
  readonly zone = signal('');
  readonly users = signal<readonly AgendaOption[]>([]);
  readonly windows = signal<readonly ScheduleWindow[]>([]);
  readonly blocks = signal<readonly ScheduleBlock[]>([]);
  readonly ready = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly saved = signal(false);
  readonly weekdays = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];

  constructor() {
    this.api.users().pipe(takeUntilDestroyed()).subscribe({
      next: users => this.users.set(users),
      error: (failure: ApiFailure) => this.fail(failure),
    });
  }

  select(id: string): void {
    this.user.set(id); this.ready.set(false); this.error.set(''); this.saved.set(false);
    if (!id) return;
    this.busy.set(true);
    this.api.schedule(id).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: value => { this.apply(value); this.ready.set(true); },
      error: (failure: ApiFailure) => this.fail(failure),
    });
  }

  addWindow(): void { this.windows.update(items => [...items, { day: 1, start: '09:00', end: '18:00' }]); }
  addBlock(): void { this.blocks.update(items => [...items, { date: '', start: '09:00', end: '10:00', reason: '' }]); }
  removeWindow(index: number): void { this.windows.update(items => items.filter((_, i) => i !== index)); }
  removeBlock(index: number): void { this.blocks.update(items => items.filter((_, i) => i !== index)); }
  editWindow(index: number, patch: Partial<ScheduleWindow>): void {
    this.windows.update(items => items.map((item, i) => i === index ? { ...item, ...patch } : item));
  }
  editBlock(index: number, patch: Partial<ScheduleBlock>): void {
    this.blocks.update(items => items.map((item, i) => i === index ? { ...item, ...patch } : item));
  }

  save(): void {
    if (!this.user() || this.busy()) return;
    if (this.windows().some(item => !item.start || !item.end || item.start >= item.end)
        || this.blocks().some(item => !item.date || !item.start || !item.end || item.start >= item.end || !item.reason.trim())) {
      this.error.set('Completa las franjas y bloqueos con una hora final posterior al inicio.');
      return;
    }
    this.busy.set(true); this.error.set(''); this.saved.set(false);
    this.api.configure(this.user(), this.windows(), this.blocks()).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: value => { this.apply(value); this.saved.set(true); },
      error: (failure: ApiFailure) => this.fail(failure),
    });
  }

  private apply(value: VetSchedule): void {
    this.zone.set(value.zone);
    this.windows.set(value.windows.map(item => ({ ...item, start: item.start.slice(0, 5), end: item.end.slice(0, 5) })));
    this.blocks.set(value.blocks.map(item => ({ ...item, start: item.start.slice(0, 5), end: item.end.slice(0, 5) })));
  }

  private fail(failure: ApiFailure): void { this.error.set(failure.message || 'No se pudo gestionar el horario.'); }
}
