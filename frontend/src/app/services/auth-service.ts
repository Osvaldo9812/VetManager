import {NotificationStore} from '../core/notification-store';
import {BranchSelection} from '../core/branch-selection';
import { HttpClient, HttpContext, HttpContextToken } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, defer, finalize, firstValueFrom, from, map, of, shareReplay, switchMap, tap } from 'rxjs';
import { API_BASE_URL } from '../core/api-base-url';
import { SessionStore } from '../core/session-store';
import { AccessGrant, AuthUser } from '../models/auth';

export const SESSION_REQUEST = new HttpContextToken(() => false);

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly store = inject(SessionStore);
  private readonly base = inject(API_BASE_URL) + '/auth';
  private readonly channel = typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel('vetmanager-session');
  private renewal?: Observable<AccessGrant | null>;
  private queue: Promise<unknown> = Promise.resolve();
  readonly user = this.store.user;

  constructor() {
    this.channel?.addEventListener('message', event => {
      if (event.data === 'logout') {
        this.endSession();
      }
    });
  }

  login(login: string, password: string): Observable<AccessGrant> {
    return this.serialize(() => this.post<AccessGrant>('login', { login, password }).pipe(
      tap(grant => this.store.setGrant(grant)),
    ));
  }

  ensureSession(): Observable<boolean> {
    return this.store.isCurrent() ? of(true) : this.renew().pipe(map(grant => grant !== null));
  }

  syncIdentity(): Observable<AuthUser> {
    return this.http.get<AuthUser>(this.base + '/me').pipe(tap(user => this.store.updateUser(user)));
  }

  renew(): Observable<AccessGrant | null> {
    if (!this.renewal) {
      this.renewal = this.serialize(() => this.post<AccessGrant>('refresh', {}).pipe(
        tap(grant => this.store.setGrant(grant)),
        catchError((failure: unknown) => {
          if (this.isUnauthorized(failure)) {
            this.store.setGrant(null);
          }
          return of(null);
        }),
      )).pipe(
        finalize(() => this.renewal = undefined),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    }
    return this.renewal;
  }

  logout(): Observable<void> {
    return this.serialize(() => this.post<void>('logout', {}).pipe(finalize(() => {
      this.channel?.postMessage('logout');
      this.endSession();
    })));
  }

  private readonly branches=inject(BranchSelection);
  private readonly notifications=inject(NotificationStore);
  endSession(): void {
    this.branches.clear();
    this.notifications.clear();
    this.store.setGrant(null);
    if (this.router.url.split('?')[0] !== '/login') {
      void this.router.navigate(['/login']);
    }
  }

  private post<T>(action: string, body: object): Observable<T> {
    const context = new HttpContext().set(SESSION_REQUEST, true);
    return this.http.get<{ token: string }>(this.base + '/csrf', { context }).pipe(
      switchMap(({ token }) => this.http.post<T>(this.base + '/' + action, body, {
        context,
        headers: { 'X-XSRF-TOKEN': token },
      })),
    );
  }

  private serialize<T>(request: () => Observable<T>): Observable<T> {
    return defer(() => {
      const execute = () => firstValueFrom(request());
      const operation = this.queue.then(async () => {
        if (typeof navigator !== 'undefined' && navigator.locks) {
          return await navigator.locks.request('vetmanager-session', execute);
        }
        return await execute();
      });
      this.queue = operation.catch(() => undefined);
      return from(operation);
    });
  }

  private isUnauthorized(failure: unknown): boolean {
    return typeof failure === 'object' && failure !== null && 'status' in failure && failure.status === 401;
  }
}
