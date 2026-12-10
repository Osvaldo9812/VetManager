import { BranchSelection } from './branch-selection';
import { DOCUMENT } from '@angular/common';
import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injector, inject } from '@angular/core';
import { catchError, of, switchMap, throwError } from 'rxjs';
import { ApiFailure, FieldError } from '../models/api';
import { API_BASE_URL } from './api-base-url';
import { SessionStore } from './session-store';
import { AuthService, SESSION_REQUEST } from '../services/auth-service';

function isVetManagerRequest(url: string): boolean {
  const document = inject(DOCUMENT);
  const base = new URL(inject(API_BASE_URL), document.baseURI);
  const target = new URL(url, document.baseURI);
  const prefix = base.pathname.replace(/\/$/, '');
  return target.origin === document.location.origin && target.origin === base.origin
    && (target.pathname === prefix || target.pathname.startsWith(prefix + '/'));
}

export const apiAuthInterceptor: HttpInterceptorFn = (request, next) => {
  if (request.context.get(SESSION_REQUEST) || !isVetManagerRequest(request.url)
      || request.headers.has('Authorization')) {
    return next(request);
  }
  const branch=inject(BranchSelection).id();
  if(branch&&!/\/(auth|branches)(\/|$)/.test(request.url))request=request.clone({setHeaders:{'X-Branch-Id':branch}});
  const store = inject(SessionStore);
  const injector = inject(Injector);
  const token = store.accessToken();
  const authorized = (access: string) => request.clone({ setHeaders: { Authorization: `Bearer ${access}` } });
  return next(token ? authorized(token) : request).pipe(catchError((failure: unknown) => {
    if (!token || !isUnauthorized(failure)) {
      return throwError(() => failure);
    }
    const auth = injector.get(AuthService);
    const latest = store.accessToken();
    const replacement = latest && latest !== token && store.isCurrent() ? of(latest)
      : auth.renew().pipe(switchMap(grant => of(grant?.accessToken ?? null)));
    return replacement.pipe(switchMap(access => {
      if (!access) {
        auth.endSession();
      }
      if (!access || !['GET', 'HEAD'].includes(request.method)) {
        return throwError(() => failure);
      }
      return next(authorized(access)).pipe(catchError((retried: unknown) => {
        if (isUnauthorized(retried)) {
          auth.endSession();
        }
        return throwError(() => retried);
      }));
    }));
  }));
};

function isUnauthorized(value: unknown): boolean {
  return isRecord(value) && value['status'] === 401;
}

export const apiErrorInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isVetManagerRequest(request.url)) {
    return next(request);
  }
  return next(request).pipe(catchError((error: unknown) =>
    throwError(() => error instanceof HttpErrorResponse ? normalizeFailure(error) : error),
  ));
};

function normalizeFailure(response: HttpErrorResponse): ApiFailure {
  const body: unknown = response.error;
  const problem = isRecord(body) ? body : {};
  const detail = typeof problem['detail'] === 'string' ? problem['detail'] : undefined;
  const code = typeof problem['code'] === 'string' ? problem['code'] : `HTTP_${response.status}`;
  const traceId = typeof problem['traceId'] === 'string'
    ? problem['traceId']
    : response.headers.get('X-Trace-Id') ?? undefined;
  return {
    status: response.status,
    code,
    traceId,
    message: response.status === 0 ? 'No se pudo establecer comunicación con el servicio.'
      : response.status >= 500 ? 'El servicio no pudo responder correctamente.'
      : detail || 'La solicitud no se pudo completar.',
    errors: Array.isArray(problem['errors']) ? problem['errors'].filter(isFieldError) : [],
  };
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

function isFieldError(value: unknown): value is FieldError {
  return isRecord(value) && typeof value['code'] === 'string'
    && (typeof value['field'] === 'string' || value['field'] === null);
}
