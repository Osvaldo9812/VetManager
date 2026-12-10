import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { API_BASE_URL } from '../core/api-base-url';
import { ClinicalInput, PetDetail, PetInput, PetOption, PetPage, PetState, PetSummary, WeightInput } from '../models/pet';

@Injectable({ providedIn: 'root' })
export class PetApi {
  private readonly http = inject(HttpClient);
  private readonly url = inject(API_BASE_URL) + '/pets';

  list(q: string, state: PetState, page: number, speciesId: string, ownerId?: string) {
    return this.http.get<PetPage>(this.url, { params: { q, state, page,
      ...(speciesId && { speciesId }), ...(ownerId && { ownerId }) } });
  }
  species() { return this.http.get<readonly PetOption[]>(this.url + '/species'); }
  breeds(speciesId: string) { return this.http.get<readonly PetOption[]>(this.url + '/species/' + speciesId + '/breeds'); }
  owners(q: string, activeOnly: boolean) {
    return this.http.get<readonly PetOption[]>(this.url + '/owners', { params: { q, activeOnly } });
  }
  get(id: string) { return this.http.get<PetDetail>(this.url + '/' + id); }
  save(value: PetInput, id: string | null) {
    return id ? this.http.put<PetSummary>(this.url + '/' + id, value) : this.http.post<PetSummary>(this.url, value);
  }
  archive(id: string) { return this.http.delete<void>(this.url + '/' + id); }
  photo(id: string) { return this.http.get(this.url + '/' + id + '/photo', { responseType: 'blob' }); }
  upload(id: string, file: File) {
    const body = new FormData();
    body.append('file', file);
    return this.http.put<void>(this.url + '/' + id + '/photo', body);
  }
  clinical(id: string, input: ClinicalInput) { return this.http.put<void>(this.url + '/' + id + '/clinical', input); }
  weigh(id: string, input: WeightInput) { return this.http.post<void>(this.url + '/' + id + '/weights', input); }
}
