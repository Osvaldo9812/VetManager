import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { API_BASE_URL } from '../core/api-base-url';
import { OwnerDetail, OwnerFilters, OwnerInput, OwnerPage, OwnerSummary } from '../models/owner';

@Injectable({ providedIn: 'root' })
export class OwnerService {
  private readonly http = inject(HttpClient);
  private readonly url = inject(API_BASE_URL) + '/owners';

  list(filters: OwnerFilters) {
    const { q, state, registeredFrom, registeredTo, page } = filters;
    return this.http.get<OwnerPage>(this.url, { params: {
      page, state,
      ...(q && { q }),
      ...(registeredFrom && { registeredFrom }),
      ...(registeredTo && { registeredTo }),
    } });
  }

  get(id: string) {
    return this.http.get<OwnerDetail>(this.url + '/' + id);
  }

  save(input: OwnerInput, id?: string) {
    return id ? this.http.put<OwnerSummary>(this.url + '/' + id, input)
      : this.http.post<OwnerSummary>(this.url, input);
  }

  archive(id: string) {
    return this.http.delete<void>(this.url + '/' + id);
  }
}
