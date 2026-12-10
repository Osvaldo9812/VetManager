import { DatePipe, KeyValuePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { finalize, Observable, switchMap, tap } from 'rxjs';
import { AuthService } from '../../services/auth-service';
import { ClinicalKind, clinicalKinds, MedicalApi, MedicalAttachment, MedicalHistory, MedicalRecord } from '../../services/medical-api';

@Component({
  imports: [DatePipe, KeyValuePipe, RouterLink, ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule],
  templateUrl: './medical-record.html',
  styleUrl: './medical-record.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MedicalRecordPage {
  private readonly api = inject(MedicalApi);
  private readonly destroy = inject(DestroyRef);
  private readonly auth = inject(AuthService);
  readonly pet = inject(ActivatedRoute).snapshot.paramMap.get('id')!;
  readonly record = signal<MedicalRecord | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly status = signal('');
  readonly editor = signal(false);
  readonly correcting = signal<MedicalHistory | null>(null);
  readonly selected = signal('ALL');
  readonly file = signal<File | null>(null);
  readonly kinds = clinicalKinds;
  readonly eventTypes: Record<string, string> = {
    ...clinicalKinds, CONSULTATION: 'Consulta', CONSULTATION_AMENDMENT: 'Enmienda de consulta',
    VACCINE: 'Vacuna', DEWORMING: 'Desparasitación', PRESCRIPTION: 'Receta',
    LABORATORY: 'Estudio de laboratorio', SURGERY: 'Cirugía y procedimiento',
    HOSPITALIZATION: 'Ingreso hospitalario', HOSPITALIZATION_MONITORING: 'Evolución hospitalaria',
    HOSPITALIZATION_DISCHARGE: 'Alta hospitalaria',
    WEIGHT: 'Peso', ATTACHMENT: 'Documento', CORRECTION: 'Corrección',
  };
  readonly timeline = computed(() => (this.record()?.timeline ?? []).filter(event =>
    this.selected() === 'ALL' || event.type === this.selected()));
  readonly canWrite = computed(() => this.auth.user()?.permissions.includes('MEDICAL_WRITE') && !this.record()?.archived);
  readonly canConsult = computed(() => this.auth.user()?.permissions.includes('CONSULTATION_WRITE'));
  readonly canPrevent = computed(() => this.auth.user()?.permissions.includes('PREVENTIVE_READ'));
  readonly canPrescribe = computed(() => this.auth.user()?.permissions.includes('PRESCRIPTION_READ'));
  readonly canHospitalize = computed(() => this.auth.user()?.permissions.includes('HOSPITALIZATION_READ'));
  readonly canOperate = computed(() => this.auth.user()?.permissions.includes('SURGERY_READ'));
  readonly canOrderStudy = computed(() => this.auth.user()?.permissions.includes('LAB_READ'));
  readonly form = inject(NonNullableFormBuilder).group({
    kind: ['BACKGROUND' as ClinicalKind],
    title: ['', [Validators.required, Validators.maxLength(120)]],
    content: ['', [Validators.required, Validators.maxLength(4000)]],
    date: [''], reason: [''],
  });

  constructor() { this.load(this.api.get(this.pet)); }

  open(entry: MedicalHistory | null = null): void {
    this.correcting.set(entry);
    this.form.reset({ kind: entry?.kind ?? 'BACKGROUND', title: entry?.title ?? '', content: entry?.content ?? '' });
    this.editor.set(true);
  }

  save(): void {
    this.form.markAllAsTouched();
    const { kind, title, content, date, reason } = this.form.getRawValue();
    const entry = this.correcting();
    if (this.form.invalid || !title.trim() || !content.trim() || (entry && !reason.trim())) {
      this.error.set('Completa los campos obligatorios.');
      return;
    }
    if (entry) {
      this.mutate(this.api.correct(this.pet, entry.id, { title, content, reason }), () => this.editor.set(false));
    } else {
      const occurredAt = date ? new Date(date) : new Date();
      if (!Number.isFinite(occurredAt.getTime()) || occurredAt.getTime() > Date.now()) {
        this.error.set('Indica una fecha válida que no sea futura.');
        return;
      }
      this.mutate(this.api.append(this.pet, { kind, title, content, occurredAt: occurredAt.toISOString() }),
        () => this.editor.set(false));
    }
  }

  pick(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file.set(input.files?.[0] ?? null);
    input.value = '';
  }

  upload(): void {
    const file = this.file();
    if (!file) return;
    if (!file.size || file.size > 2 * 1024 * 1024) {
      this.error.set('Adjunta un documento de hasta 2 MiB.');
      return;
    }
    this.mutate(this.api.attach(this.pet, file), () => this.file.set(null));
  }

  download(file: MedicalAttachment): void {
    this.error.set('');
    this.api.download(this.pet, file.id).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: blob => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = file.name;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      },
      error: () => this.error.set('No se pudo descargar el documento.'),
    });
  }

  private mutate(request: Observable<void>, done: () => void): void {
    if (this.busy()) return;
    this.load(request.pipe(tap(() => { done(); this.status.set('Cambio registrado.'); }),
      switchMap(() => this.api.get(this.pet))));
  }

  private load(request: Observable<MedicalRecord>): void {
    this.error.set('');
    this.status.set('');
    this.busy.set(true);
    request.pipe(takeUntilDestroyed(this.destroy), finalize(() => this.busy.set(false))).subscribe({
      next: value => this.record.set(value),
      error: failure => this.error.set(failure?.message ?? 'No se pudo completar la operación.'),
    });
  }
}
