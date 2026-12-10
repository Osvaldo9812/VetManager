import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, ChangeDetectorRef, Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule, NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { finalize, Observable, skip } from 'rxjs';
import { PetSummary } from '../../models/pet';
import { AuthService } from '../../services/auth-service';
import { Catalog, ConsultationApi, Detail, Draft, Summary, VitalDefinition } from '../../services/consultation-api';
import { PetApi } from '../../services/pet-api';

@Component({
  imports: [DatePipe, FormsModule, RouterLink, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule],
  templateUrl: './consultations.html',
  styleUrl: './consultations.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Consultations {
  private readonly api = inject(ConsultationApi);
  private readonly petsApi = inject(PetApi);
  private readonly auth = inject(AuthService);
  private readonly destroy = inject(DestroyRef);
  private readonly changes = inject(ChangeDetectorRef);
  private readonly route = inject(ActivatedRoute);
  appointment = this.route.snapshot.queryParamMap.get('cita');
  filter = this.route.snapshot.queryParamMap.get('mascota');
  requestedVet = this.route.snapshot.queryParamMap.get('veterinario');
  catalog: Catalog = { veterinarians: [], diagnoses: [], vitals: [] };
  pets: readonly PetSummary[] = [];
  history: Summary[] = [];
  detail?: Detail;
  draft?: Draft;
  busy = false;
  error = '';
  notice = '';
  page = 0;
  more = false;
  query = '';
  opening = { petId: this.filter ?? '', vetId: '', reason: '' };
  amendment = { reason: '', content: '' };
  newDiagnosis = { code: '', name: '' };
  newVital: VitalDefinition = { code: '', name: '', unit: '', min: 0, max: 100 };
  readonly coreVitals = [
    { key: 'weight', label: 'Peso (kg)', min: 0.001, max: 99999, step: 0.001 },
    { key: 'temperature', label: 'Temperatura (°C)', min: 0.1, max: 100, step: 0.01 },
    { key: 'heartRate', label: 'Frecuencia cardíaca (lpm)', min: 1, max: 3000, step: 1 },
    { key: 'respiratoryRate', label: 'Frecuencia respiratoria (rpm)', min: 1, max: 3000, step: 1 },
  ] as const;
  readonly fields = [
    { key: 'examination', label: 'Exploración física' }, { key: 'assessment', label: 'Evaluación clínica' },
    { key: 'differential', label: 'Diagnóstico diferencial' }, { key: 'treatment', label: 'Plan y tratamiento' },
    { key: 'prognosis', label: 'Pronóstico' },
  ] as const;

  constructor() {
    this.loadCatalog();
    if (this.canRead()) this.loadHistory();
    if (this.canWrite()) this.findPets();
    this.route.queryParamMap.pipe(skip(1), takeUntilDestroyed(this.destroy)).subscribe(params => {
      this.appointment = params.get('cita');
      this.filter = params.get('mascota');
      this.requestedVet = params.get('veterinario');
      this.opening = { petId: this.filter ?? '', vetId: this.requestedVet ?? this.catalog.veterinarians[0]?.id ?? '', reason: '' };
      this.detail = undefined;
      this.draft = undefined;
      this.page = 0;
      if (this.canRead()) this.loadHistory();
      this.changes.markForCheck();
    });
  }

  canWrite() { return this.has('CONSULTATION_WRITE'); }
  canRead() { return this.canWrite() || this.has('CONSULTATION_MEASURE'); }
  canConfigure() { return this.has('CONSULTATION_CONFIG'); }
  canPrevent() { return this.has('PREVENTIVE_WRITE'); }
  canPrescribe() { return this.has('PRESCRIPTION_WRITE'); }
  canHospitalize() { return this.has('HOSPITALIZATION_WRITE'); }
  canOperate() { return this.has('SURGERY_WRITE'); }
  canOrderStudy() { return this.has('LAB_REQUEST'); }
  hasFilteredPet() { return this.pets.some(pet => pet.id === this.filter); }

  findPets(): void {
    this.petsApi.list(this.query.trim(), 'ACTIVE', 0, '').pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: result => { this.pets = result.items; this.changes.markForCheck(); },
      error: failure => { this.error = failure.message; this.changes.markForCheck(); },
    });
  }

  open(form: NgForm): void {
    if (form.invalid || this.busy) return;
    this.run(this.api.open({ ...this.opening, appointmentId: this.appointment }), detail => {
      this.show(detail);
      this.opening.reason = '';
      this.loadHistory();
    });
  }

  select(id: string): void { this.run(this.api.get(id), detail => this.show(detail)); }

  save(form: NgForm): void {
    if (!this.detail || !this.draft || form.invalid) return;
    this.run(this.api.save(this.detail.summary.id, this.draft, this.detail.measurementsOnly), detail => {
      this.show(detail);
      form.form.markAsPristine();
      this.notice = 'Borrador guardado.';
      this.loadHistory();
    });
  }

  close(): void {
    if (!this.detail || !this.canWrite()) return;
    this.run(this.api.close(this.detail.summary.id, this.detail.version), detail => {
      this.show(detail);
      this.notice = 'Consulta finalizada.';
      this.loadHistory();
    });
  }

  amend(form: NgForm): void {
    if (!this.detail || form.invalid) return;
    this.run(this.api.amend(this.detail.summary.id, this.amendment.reason, this.amendment.content), detail => {
      this.show(detail);
      this.notice = 'Enmienda registrada.';
    });
  }

  addDiagnosis(form: NgForm): void {
    if (form.invalid) return;
    this.run(this.api.addDiagnosis(this.newDiagnosis.code, this.newDiagnosis.name), () => {
      this.newDiagnosis = { code: '', name: '' };
      this.loadCatalog();
    });
  }

  addVital(form: NgForm): void {
    if (form.invalid) return;
    this.run(this.api.addVital(this.newVital), () => {
      this.newVital = { code: '', name: '', unit: '', min: 0, max: 100 };
      this.loadCatalog();
    });
  }

  pageBy(delta: number): void { this.page += delta; this.loadHistory(); }

  setExtra(code: string, value: number | null): void {
    if (!this.draft) return;
    if (value === null) delete this.draft.vitals.extra[code];
    else this.draft.vitals.extra[code] = value;
  }

  addSelection(form: NgForm): void {
    this.draft?.diagnoses.push({ catalogId: '', certainty: 'SUSPECTED' });
    form.form.markAsDirty();
  }

  removeDiagnosis(index: number, form: NgForm): void {
    this.draft?.diagnoses.splice(index, 1);
    form.form.markAsDirty();
  }

  private has(permission: string): boolean { return this.auth.user()?.permissions.includes(permission) ?? false; }

  private show(detail: Detail): void {
    this.detail = detail;
    this.amendment = { reason: '', content: '' };
    this.draft = {
      version: detail.version, reason: detail.summary.reason, examination: detail.examination ?? '',
      assessment: detail.assessment ?? '', differential: detail.differential ?? '', treatment: detail.treatment ?? '',
      prognosis: detail.prognosis ?? '', vitals: detail.vitals
        ? { ...detail.vitals, extra: { ...detail.vitals.extra } }
        : { weight: null, temperature: null, heartRate: null, respiratoryRate: null, extra: {} },
      diagnoses: detail.diagnoses.map(({ catalogId, certainty }) => ({ catalogId, certainty })),
    };
  }

  private loadCatalog(): void {
    this.api.catalog().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: data => {
        this.catalog = data;
        this.opening.vetId = this.requestedVet ?? data.veterinarians[0]?.id ?? '';
        this.changes.markForCheck();
      },
      error: failure => { this.error = failure.message; this.changes.markForCheck(); },
    });
  }

  private loadHistory(): void {
    this.api.history(this.page, this.filter ?? undefined).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: result => { this.more = result.length > 20; this.history = result.slice(0, 20); this.changes.markForCheck(); },
      error: failure => { this.error = failure.message; this.changes.markForCheck(); },
    });
  }

  private run<T>(request: Observable<T>, done: (value: T) => void): void {
    if (this.busy) return;
    this.error = '';
    this.notice = '';
    this.busy = true;
    request.pipe(takeUntilDestroyed(this.destroy), finalize(() => { this.busy = false; this.changes.markForCheck(); }))
      .subscribe({ next: done, error: failure => { this.error = failure.message; } });
  }
}
