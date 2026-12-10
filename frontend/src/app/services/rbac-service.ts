import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { API_BASE_URL } from '../core/api-base-url';
import { AccountInput, CatalogEntry, ManagedRole, ManagedUser, UserPage } from '../models/rbac';

@Injectable({ providedIn: 'root' })
export class RbacService {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL);

  users(page: number) {
    return this.http.get<UserPage>(this.base + '/users', { params: { page } });
  }

  roles() {
    return this.http.get<readonly ManagedRole[]>(this.base + '/roles');
  }

  permissions() {
    return this.http.get<readonly CatalogEntry[]>(this.base + '/permissions');
  }

  saveUser(input: AccountInput, id?: string) {
    const url = this.base + '/users';
    return id ? this.http.put<ManagedUser>(url + '/' + id, input)
      : this.http.post<ManagedUser>(url, input);
  }

  setActive(id: string, active: boolean) {
    return this.http.put<ManagedUser>(this.base + '/users/' + id + '/status', { active });
  }

  assignRoles(id: string, ids: readonly string[]) {
    return this.http.put<ManagedUser>(this.base + '/users/' + id + '/roles', { ids });
  }

  assignPermissions(id: string, ids: readonly string[]) {
    return this.http.put<ManagedRole>(this.base + '/roles/' + id + '/permissions', { ids });
  }

  saveEntry(kind: 'roles' | 'permissions', code: string, id?: string) {
    const url = this.base + '/' + kind;
    return id ? this.http.put<CatalogEntry>(url + '/' + id, { code })
      : this.http.post<CatalogEntry>(url, { code });
  }

  deleteEntry(kind: 'roles' | 'permissions', id: string) {
    return this.http.delete<void>(this.base + '/' + kind + '/' + id);
  }
}
