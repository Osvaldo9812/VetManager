import { Injectable, computed, signal } from '@angular/core';
import { AccessGrant, AuthUser } from '../models/auth';

@Injectable({ providedIn: 'root' })
export class SessionStore {
  private readonly grant = signal<AccessGrant | null>(null);
  readonly accessToken = computed(() => this.grant()?.accessToken ?? null);
  readonly user = computed(() => this.grant()?.user ?? null);

  isCurrent(): boolean {
    return Date.parse(this.grant()?.expiresAt ?? '') > Date.now() + 5000;
  }

  setGrant(grant: AccessGrant | null): void {
    this.grant.set(grant);
  }

  updateUser(user: AuthUser): void {
    this.grant.update(current => current?.user.id === user.id ? { ...current, user } : current);
  }
}
