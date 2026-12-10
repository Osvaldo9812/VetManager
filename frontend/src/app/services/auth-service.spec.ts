import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthService } from './auth-service';
import { SessionStore } from '../core/session-store';

describe('Sesión Angular', () => {
  let http: HttpTestingController;
  let auth: AuthService;
  const navigate = vi.fn().mockResolvedValue(true);
  const grant = {
    accessToken: 'demo-access', expiresAt: new Date(Date.now() + 60_000).toISOString(),
    user: { id: '1', name: 'Cuenta', roles: [], permissions: [] },
  };
  const tick = () => new Promise(resolve => setTimeout(resolve, 0));

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(),
        { provide: Router, useValue: { url: '/agenda', navigate } }],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('hace login con CSRF y guarda únicamente el access token en memoria', async () => {
    const result = firstValueFrom(auth.login('cuenta', 'prueba'));
    await tick();
    http.expectOne('/api/v1/auth/csrf').flush({ token: 'csrf-demo' });
    const request = http.expectOne('/api/v1/auth/login');
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('csrf-demo');
    request.flush(grant);
    expect(await result).toEqual(grant);
    expect(TestBed.inject(SessionStore).accessToken()).toBe('demo-access');
  });

  it('comparte una sola renovación entre solicitudes simultáneas', async () => {
    const first = firstValueFrom(auth.renew());
    const second = firstValueFrom(auth.renew());
    await tick();
    http.expectOne('/api/v1/auth/csrf').flush({ token: 'csrf-demo' });
    http.expectOne('/api/v1/auth/refresh').flush(grant);
    expect(await first).toEqual(grant);
    expect(await second).toEqual(grant);
  });

  it('borra la sesión local al confirmar logout', async () => {
    TestBed.inject(SessionStore).setGrant(grant);
    const result = firstValueFrom(auth.logout());
    await tick();
    http.expectOne('/api/v1/auth/csrf').flush({ token: 'csrf-demo' });
    http.expectOne('/api/v1/auth/logout').flush(null);
    await result;
    expect(TestBed.inject(SessionStore).accessToken()).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });
  it('cierra la sesión local aunque el servidor no pueda confirmar logout', async () => {
    TestBed.inject(SessionStore).setGrant(grant);
    const result = firstValueFrom(auth.logout());
    const rejected = expect(result).rejects.toMatchObject({ status: 503 });
    await tick();
    http.expectOne('/api/v1/auth/csrf').flush({ token: 'csrf-demo' });
    http.expectOne('/api/v1/auth/logout').flush({}, { status: 503, statusText: 'Unavailable' });
    await rejected;
    expect(TestBed.inject(SessionStore).accessToken()).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });

});
