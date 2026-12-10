import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from '../core/api-base-url';

export const clinicalKinds = {
  BACKGROUND: 'Antecedente', DIAGNOSIS: 'Diagnóstico', TREATMENT: 'Tratamiento', ALLERGY: 'Alergia',
};
export type ClinicalKind = keyof typeof clinicalKinds;
export interface MedicalHistory {
  id: string; kind: ClinicalKind; title: string; content: string; occurredAt: string;
  recordedAt: string; veterinarian: string; corrects: string | null; correctionReason: string | null; superseded: boolean;
}
export interface MedicalAttachment {
  id: string; name: string; size: number; recordedAt: string; veterinarian: string;
}
export interface TimelineItem { type: string; occurredAt: string; title: string; detail: string | null; author: string; }
export interface MedicalRecord {
  patient: string; archived: boolean; allergies: string | null; chronicConditions: string | null;
  history: MedicalHistory[]; attachments: MedicalAttachment[]; timeline: TimelineItem[];
}

@Injectable({ providedIn: 'root' })
export class MedicalApi {
  private readonly http = inject(HttpClient);
  private readonly url = inject(API_BASE_URL) + '/medical-records/';

  get(pet: string) { return this.http.get<MedicalRecord>(this.url + pet); }
  append(pet: string, input: { kind: ClinicalKind; title: string; content: string; occurredAt: string }) {
    return this.http.post<void>(this.url + pet + '/history', input);
  }
  correct(pet: string, id: string, input: { title: string; content: string; reason: string }) {
    return this.http.post<void>(this.url + pet + '/history/' + id + '/corrections', input);
  }
  attach(pet: string, file: File) {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<void>(this.url + pet + '/attachments', body);
  }
  download(pet: string, id: string) {
    return this.http.get(this.url + pet + '/attachments/' + id, { responseType: 'blob' });
  }
}
