import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { API_BASE_URL } from '../core/api-base-url';
import { AgendaOption, AppointmentDetail, AppointmentRow, AppointmentStatus, CalendarData, ScheduleBlock, ScheduleWindow, Slot, VetSchedule } from '../models/agenda';

@Injectable({ providedIn: 'root' })
export class AgendaApi {
  private readonly http = inject(HttpClient);
  private readonly url = inject(API_BASE_URL) + '/appointments';

  calendar(from: string, until: string, vetId: string) {
    return this.http.get<CalendarData>(this.url, { params: { from, until, ...(vetId && { vetId }) } });
  }
  upcoming(vetId: string) {
    return this.http.get<CalendarData>(this.url + '/upcoming', { params: vetId ? { vetId } : {} });
  }
  vets() { return this.http.get<readonly AgendaOption[]>(this.url + '/vets'); }
  owners(q: string) { return this.http.get<readonly AgendaOption[]>(this.url + '/owners', { params: { q } }); }
  pets(ownerId: string) { return this.http.get<readonly AgendaOption[]>(this.url + '/pets', { params: { ownerId } }); }
  detail(id: string) { return this.http.get<AppointmentDetail>(this.url + '/' + id); }
  availability(slot: Omit<Slot, 'time'>, excludeId?: string) {
    return this.http.get<{ zone: string; times: readonly string[] }>(this.url + '/availability', {
      params: { ...slot, ...(excludeId && { excludeId }) },
    });
  }
  create(ownerId: string, petId: string, reason: string, slot: Slot) {
    return this.http.post<AppointmentRow>(this.url, { ownerId, petId, reason, slot });
  }
  reschedule(id: string, reason: string, slot: Slot) {
    return this.http.put<AppointmentRow>(this.url + '/' + id + '/schedule', { reason, slot });
  }
  status(id: string, status: AppointmentStatus, reason: string) {
    return this.http.put<AppointmentRow>(this.url + '/' + id + '/status', { status, reason });
  }
  users() { return this.http.get<readonly AgendaOption[]>(this.url + '/settings'); }
  schedule(id: string) { return this.http.get<VetSchedule>(this.url + '/settings/' + id); }
  configure(id: string, windows: readonly ScheduleWindow[], blocks: readonly ScheduleBlock[]) {
    return this.http.put<VetSchedule>(this.url + '/settings/' + id, { windows, blocks });
  }
}
