import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { EMPTY, Observable, Subject, catchError, debounceTime, finalize, forkJoin, merge, of, startWith, switchMap, tap } from 'rxjs';
import { AgendaOption, AppointmentDetail, AppointmentRow, AppointmentStatus, CalendarView, appointmentLabels } from '../../models/agenda';
import { ApiFailure } from '../../models/api';
import { AgendaApi } from '../../services/agenda-api';
import { AuthService } from '../../services/auth-service';
import { StatusLabel } from '../../shared/status-label';
import { range, shift } from './calendar-range';

@Component({
  imports: [DatePipe, ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule,
    RouterLink, StatusLabel],
  templateUrl: './agenda.html',
  styleUrl: './agenda.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Agenda {
  private readonly api = inject(AgendaApi);
  private readonly auth = inject(AuthService);
  readonly canConsult = computed(() => this.auth.user()?.permissions.includes('CONSULTATION_WRITE'));
  private readonly forms = inject(NonNullableFormBuilder);
  private readonly updates = new Subject<void>();
  private readonly details = new Subject<string>();
  readonly labels = appointmentLabels;
  readonly views: readonly { id: CalendarView; label: string }[] = [
    { id: 'day', label: 'Día' }, { id: 'week', label: 'Semana' }, { id: 'month', label: 'Mes' },
  ];
  readonly weekdays = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'];
  readonly canWrite = computed(() => this.auth.user()?.permissions.includes('AGENDA_WRITE') ?? false);
  readonly canConfigure = computed(() => this.auth.user()?.permissions.includes('AGENDA_CONFIG') ?? false);
  readonly zone = signal('');
  readonly today = signal('');
  readonly selectedDate = signal('');
  readonly view = signal<CalendarView>('day');
  readonly selectedVet = signal('');
  readonly vets = signal<readonly AgendaOption[]>([]);
  readonly owners = signal<readonly AgendaOption[]>([]);
  readonly pets = signal<readonly AgendaOption[]>([]);
  readonly appointments = signal<readonly AppointmentRow[]>([]);
  readonly upcoming = signal<readonly AppointmentRow[]>([]);
  readonly current = signal<AppointmentDetail | null>(null);
  readonly editor = signal<'new' | 'reschedule' | null>(null);
  readonly nextStatus = signal<AppointmentStatus | null>(null);
  readonly busy = signal(false);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly notice = signal('');
  readonly slots = signal<readonly string[] | null>(null);
  readonly days = computed(() => this.selectedDate() ? range(this.selectedDate(), this.view()).days : []);
  readonly grouped = computed(() => {
    const byDay = new Map<string, AppointmentRow[]>();
    for (const row of this.appointments()) {
      const items = byDay.get(row.date) ?? [];
      items.push(row);
      byDay.set(row.date, items);
    }
    return byDay;
  });
  readonly form = this.forms.group({
    ownerId: [''], petId: [''], vetId: ['', Validators.required], date: ['', Validators.required],
    duration: [30, [Validators.required, Validators.min(5), Validators.max(480)]],
    time: ['', Validators.required], reason: ['', [Validators.required, Validators.maxLength(255)]],
  });
  readonly ownerSearch = this.forms.control('');
  readonly statusReason = this.forms.control('', Validators.maxLength(255));

  constructor() {
    this.updates.pipe(switchMap(() => {
      const { from, until } = range(this.selectedDate(), this.view());
      this.loading.set(true);
      return forkJoin({ calendar: this.api.calendar(from, until, this.selectedVet()), next: this.api.upcoming(this.selectedVet()) })
        .pipe(catchError(error => this.fail(error)), finalize(() => this.loading.set(false)));
    }), takeUntilDestroyed()).subscribe(({ calendar, next }) => {
      this.appointments.set(calendar.appointments);
      this.upcoming.set(next.appointments);
    });
    this.details.pipe(switchMap(id => this.api.detail(id).pipe(catchError(error => this.fail(error)))),
      takeUntilDestroyed()).subscribe(value => this.current.set(value));
    forkJoin({ next: this.api.upcoming(''), vets: this.api.vets() }).pipe(takeUntilDestroyed()).subscribe({
      next: ({ next, vets }) => {
        this.zone.set(next.zone);
        this.today.set(next.today);
        this.selectedDate.set(next.today);
        this.vets.set(vets);
        this.reload();
      },
      error: (failure: ApiFailure) => { this.fail(failure); this.loading.set(false); },
    });
    this.ownerSearch.valueChanges.pipe(startWith(''), debounceTime(220),
      switchMap(q => this.api.owners(q.trim()).pipe(catchError(error => { this.fail(error); return of([]); }))),
      takeUntilDestroyed()).subscribe(value => this.owners.set(value));
    this.form.controls.ownerId.valueChanges.pipe(switchMap(id => {
      this.form.controls.petId.setValue('');
      this.pets.set([]);
      return id ? this.api.pets(id).pipe(catchError(error => { this.fail(error); return of([]); })) : of([]);
    }), takeUntilDestroyed()).subscribe(value => this.pets.set(value));
    merge(this.form.controls.date.valueChanges, this.form.controls.vetId.valueChanges, this.form.controls.duration.valueChanges)
      .pipe(takeUntilDestroyed()).subscribe(() => {
        this.slots.set(null);
        this.form.controls.time.setValue('');
      });
  }

  reload(): void { if (this.selectedDate()) this.updates.next(); }

  navigate(amount: number): void { this.setDate(shift(this.selectedDate(), this.view(), amount)); }

  setDate(value: string): void {
    if (!value || !/^\d{4}-\d{2}-\d{2}$/.test(value) || value < '1000-02-01' || value > '9998-11-30') return;
    this.selectedDate.set(value);
    this.reload();
  }

  setView(view: CalendarView): void { this.view.set(view); this.reload(); }
  openDay(day: string): void { this.view.set('day'); this.setDate(day); }

  open(row: AppointmentRow): void {
    if (this.busy()) return;
    this.dismiss();
    this.details.next(row.id);
  }

  start(row?: AppointmentRow): void {
    this.editor.set(row ? 'reschedule' : 'new');
    this.nextStatus.set(null);
    this.error.set('');
    this.notice.set('');
    this.slots.set(null);
    this.form.reset({
      vetId: row?.vetId ?? this.selectedVet(), date: row?.date ?? this.selectedDate(),
      duration: row?.duration ?? 30,
    });
  }

  availability(): void {
    const { date, vetId, duration } = this.form.getRawValue();
    if (!date || !vetId || !Number.isInteger(duration) || duration < 5 || duration > 480) {
      this.error.set('Selecciona veterinario, fecha y una duración de 5 a 480 minutos.');
      return;
    }
    this.error.set('');
    this.slots.set(null);
    this.form.controls.time.setValue('');
    this.busy.set(true);
    const mode = this.editor();
    this.api.availability({ date, vetId, duration }, mode === 'reschedule' ? this.current()?.appointment.id : undefined)
      .pipe(finalize(() => this.busy.set(false))).subscribe({
        next: result => {
          const current = this.form.getRawValue();
          if (this.editor() === mode && current.date === date && current.vetId === vetId && current.duration === duration) {
            this.slots.set(result.times.map(time => time.slice(0, 5)));
          }
        },
        error: (failure: ApiFailure) => this.fail(failure),
      });
  }

  save(): void {
    const { ownerId, petId, reason, ...slot } = this.form.getRawValue();
    const mode = this.editor();
    const current = this.current()?.appointment;
    if (this.busy() || !mode || this.form.invalid || !reason.trim() || !this.slots()?.includes(slot.time)
        || (mode === 'new' && (!ownerId || !petId))) {
      this.error.set('Completa los datos y selecciona una hora disponible.');
      return;
    }
    if (mode === 'reschedule' && current) this.mutate(this.api.reschedule(current.id, reason.trim(), slot));
    else if (mode === 'new') this.mutate(this.api.create(ownerId, petId, reason.trim(), slot));
  }

  statuses(row: AppointmentRow): readonly AppointmentStatus[] {
    const started = Date.parse(row.start) <= Date.now();
    switch (row.status) {
      case 'PENDING': return started ? ['CONFIRMED', 'CHECKED_IN', 'CANCELLED', 'NO_SHOW'] : ['CONFIRMED', 'CHECKED_IN', 'CANCELLED'];
      case 'CONFIRMED': return started ? ['CHECKED_IN', 'CANCELLED', 'NO_SHOW'] : ['CHECKED_IN', 'CANCELLED'];
      case 'CHECKED_IN': return started ? ['IN_PROGRESS', 'CANCELLED'] : ['CANCELLED'];
      case 'IN_PROGRESS': return ['COMPLETED'];
      default: return [];
    }
  }

  chooseStatus(status: AppointmentStatus): void {
    this.nextStatus.set(status);
    this.statusReason.reset();
  }

  changeStatus(): void {
    const status = this.nextStatus(), id = this.current()?.appointment.id;
    const reason = this.statusReason.value.trim();
    if (!status || !id || this.busy() || this.statusReason.invalid) return;
    if (status === 'CANCELLED' && !reason) {
      this.error.set('Indica el motivo de cancelación.');
      return;
    }
    this.mutate(this.api.status(id, status, reason));
  }

  dismiss(): void {
    this.current.set(null); this.editor.set(null); this.nextStatus.set(null); this.error.set(''); this.notice.set('');
  }

  tone(status: AppointmentStatus): 'info' | 'success' | 'neutral' {
    if (status === 'COMPLETED') return 'success';
    return ['CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS'].includes(status) ? 'info' : 'neutral';
  }

  private mutate(request: Observable<AppointmentRow>): void {
    this.error.set('');
    this.busy.set(true);
    request.pipe(tap(row => {
      this.editor.set(null);
      this.nextStatus.set(null);
      this.notice.set('Cambio guardado.');
      this.reload();
      this.details.next(row.id);
    }), finalize(() => this.busy.set(false))).subscribe({ error: (failure: ApiFailure) => this.fail(failure) });
  }

  private fail(failure: ApiFailure) {
    this.error.set(failure.message || 'No se pudo completar la operación de agenda.');
    return EMPTY;
  }
}
