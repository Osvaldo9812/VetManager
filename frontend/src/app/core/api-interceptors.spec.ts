import {BranchSelection} from './branch-selection';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { HealthService } from '../services/health-service';
import { apiAuthInterceptor, apiErrorInterceptor } from './api-interceptors';
import { SessionStore } from './session-store';
import { HttpClient } from '@angular/common/http';
import { of } from 'rxjs';
import { AuthService } from '../services/auth-service';

describe('HTTP de VetManager', () => {
  let http: HttpTestingController;
  const renew = vi.fn();

  beforeEach(() => {
    renew.mockReset();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([apiAuthInterceptor, apiErrorInterceptor])),
        provideHttpClientTesting(), { provide: AuthService, useValue: { renew } }],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('envía la sucursal solo a operaciones de la API propia',()=>{
    TestBed.inject(BranchSelection).set('2');const client=TestBed.inject(HttpClient);
    for(const url of ['/api/v1/sales','/api/v1/auth/me','/api/v1/branches/context','https://example.invalid/api/v1/sales']){
      client.get(url).subscribe();const request=http.expectOne(url);expect(request.request.headers.get('X-Branch-Id')).toBe(url==='/api/v1/sales'?'2':null);request.flush({});
    }
  });
  it('consulta salud en la API propia', () => {
    let status: string | undefined;
    TestBed.inject(HealthService).check().subscribe(response => status = response.status);
    const request = http.expectOne('/api/v1/health');
    expect(request.request.method).toBe('GET');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush({ status: 'UP' });
    expect(status).toBe('UP');
  });

  it('adjunta el token solo a la API propia', () => {
    TestBed.inject(SessionStore).setGrant({
      accessToken: 'token-de-prueba', expiresAt: new Date(Date.now() + 60_000).toISOString(),
      user: { id: '1', name: 'Prueba', roles: [], permissions: [] },
    });
    const client = TestBed.inject(HttpClient);
    for (const url of ['/api/v1/health', '/api/v10/health', 'https://example.invalid/api/v1/health']) {
      client.get(url).subscribe();
      const request = http.expectOne(url);
      expect(request.request.headers.get('Authorization')).toBe(
        url === '/api/v1/health' ? 'Bearer token-de-prueba' : null,
      );
      request.flush({});
    }
  });

  it('normaliza Problem Details y conserva los campos y la correlación', () => {
    let failure: unknown;
    TestBed.inject(HttpClient).get('/api/v1/test').subscribe({ error: error => failure = error });
    http.expectOne('/api/v1/test').flush({
      detail: 'Revisa los campos indicados.',
      code: 'VALIDACION_FALLIDA',
      errors: [{ field: 'name', code: 'VALOR_INVALIDO' }],
    }, { status: 422, statusText: 'Unprocessable Entity', headers: { 'X-Trace-Id': 'demo-422' } });
    expect(failure).toEqual({
      status: 422, code: 'VALIDACION_FALLIDA', message: 'Revisa los campos indicados.',
      traceId: 'demo-422', errors: [{ field: 'name', code: 'VALOR_INVALIDO' }],
    });
  });

  it('renueva y repite una lectura que devolvió 401', () => {
    const grant = {
      accessToken: 'nuevo', expiresAt: new Date(Date.now() + 60_000).toISOString(),
      user: { id: '1', name: 'Prueba', roles: [], permissions: [] },
    };
    renew.mockReturnValue(of(grant));
    TestBed.inject(SessionStore).setGrant({ ...grant, accessToken: 'anterior' });
    const url = '/api/v1/auth/me';
    TestBed.inject(HttpClient).get(url).subscribe();
    const original = http.expectOne(url);
    expect(original.request.headers.get('Authorization')).toBe('Bearer anterior');
    original.flush({}, { status: 401, statusText: 'Unauthorized' });
    const repeated = http.expectOne(url);
    expect(repeated.request.headers.get('Authorization')).toBe('Bearer nuevo');
    repeated.flush({});
    expect(renew).toHaveBeenCalledTimes(1);
  });
});
