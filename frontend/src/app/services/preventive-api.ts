import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from '../core/api-base-url';

export type PreventiveKind = 'VACUNA' | 'DESPARASITACION';
export interface PreventiveProduct {
  id: string; name: string; kind: PreventiveKind; manufacturer: string; unit: string; lotControlled: boolean;
}
export interface PreventiveLot { id: string; productId: string; code: string; expiresAt: string | null; origin: string; }
export interface PreventiveCatalog {
  vaccines: { product: PreventiveProduct }[]; dewormingProducts: { product: PreventiveProduct }[];
  lots: PreventiveLot[]; consultations: { id: string; pet: string; veterinarian: string }[];
  zone: string; today: string;
}
export interface PreventiveApplication {
  id: string; kind: PreventiveKind; product: string; petId: string; pet: string; appliedAt: string;
  lot: string | null; manufacturer: string | null; dose: number | null; unit: string | null;
  route: string | null; veterinarian: string; recordedBy: string | null; nextDate: string | null;
  notes: string | null; followsId: string | null; followed: boolean;
}
export interface PreventiveHistory {
  zone: string; today: string; vaccines: { application: PreventiveApplication }[];
  dewormings: { application: PreventiveApplication }[];
}
export interface PreventiveDue {
  id: string; kind: PreventiveKind; productId: string; product: string; petId: string; pet: string; dueDate: string;
  status: 'OVERDUE' | 'TODAY' | 'UPCOMING';
}
export interface PreventiveCalendar { zone: string; today: string; items: PreventiveDue[]; }
export interface ApplicationInput {
  consultationId: string; productId: string; lotId: string | null; appliedAt: string; dose: number;
  unit: string; route: string; nextDate: string | null; notes: string; followsId: string | null;
  stockQuantity?: string | null;
}
export interface ProductInput {
  sku: string; name: string; kind: PreventiveKind; manufacturer: string; unit: string; lotControlled: boolean;
}

@Injectable({ providedIn: 'root' })
export class PreventiveApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL) + '/preventive';
  catalog() { return this.http.get<PreventiveCatalog>(this.base + '/catalog'); }
  history(pet: string) { return this.http.get<PreventiveHistory>(this.base + '/pets/' + pet); }
  calendar(from: string, until: string) { return this.http.get<PreventiveCalendar>(this.base + '/calendar', { params: { from, until } }); }
  reminders(days: number) { return this.http.get<PreventiveCalendar>(this.base + '/reminders', { params: { days } }); }
  apply(input: ApplicationInput) { return this.http.post<void>(this.base + '/applications', input); }
  product(input: ProductInput) { return this.http.post<void>(this.base + '/catalog/products', input); }
  lot(productId: string, code: string, expiresAt: string) {
    return this.http.post<void>(this.base + '/catalog/lots', { productId, code, expiresAt });
  }
}
