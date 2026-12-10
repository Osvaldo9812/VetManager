import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from '../core/api-base-url';

export interface Option { id: string; name: string; }
export interface VitalDefinition { code: string; name: string; unit: string; min: number; max: number; }
export interface Catalog { veterinarians: Option[]; diagnoses: Option[]; vitals: VitalDefinition[]; }
export interface Vitals {
  weight: number | null; temperature: number | null; heartRate: number | null;
  respiratoryRate: number | null; extra: Record<string, number>;
}
export interface Summary {
  id: string; petId: string; pet: string; veterinarian: string; reason: string; openedAt: string; closedAt: string | null;
}
export type Certainty = 'SUSPECTED' | 'CONFIRMED';
export interface DiagnosisInput { catalogId: string; certainty: Certainty; }
export interface Detail {
  summary: Summary; version: number; editable: boolean; measurementsOnly: boolean; canAmend: boolean;
  examination: string | null; assessment: string | null; differential: string | null;
  treatment: string | null; prognosis: string | null; vitals: Vitals | null;
  diagnoses: (DiagnosisInput & { name: string })[];
  amendments: { id: string; veterinarian: string; createdAt: string; reason: string; content: string }[];
}
export interface Draft {
  version: number; reason: string; examination: string; assessment: string; differential: string;
  treatment: string; prognosis: string; vitals: Vitals; diagnoses: DiagnosisInput[];
}

@Injectable({ providedIn: 'root' })
export class ConsultationApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL) + '/consultations';

  catalog() { return this.http.get<Catalog>(this.base + '/catalog'); }
  history(page: number, pet?: string) {
    return this.http.get<Summary[]>(this.base, { params: { page, ...(pet && { pet }) } });
  }
  get(id: string) { return this.http.get<Detail>(this.base + '/' + id); }
  open(input: { petId: string; vetId: string; appointmentId: string | null; reason: string }) {
    return this.http.post<Detail>(this.base, input);
  }
  save(id: string, draft: Draft, measurementsOnly: boolean) {
    return measurementsOnly
      ? this.http.put<Detail>(this.base + '/' + id + '/measurements', { version: draft.version, vitals: draft.vitals })
      : this.http.put<Detail>(this.base + '/' + id, draft);
  }
  close(id: string, version: number) { return this.http.post<Detail>(this.base + '/' + id + '/close', { version }); }
  amend(id: string, reason: string, content: string) {
    return this.http.post<Detail>(this.base + '/' + id + '/amendments', { reason, content });
  }
  addDiagnosis(code: string, name: string) { return this.http.post<void>(this.base + '/catalog/diagnoses', { code, name }); }
  addVital(input: VitalDefinition) { return this.http.post<void>(this.base + '/catalog/vitals', input); }
}
