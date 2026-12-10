import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from '../services/auth-service';

export const consultationPermissions = ['CONSULTATION_WRITE', 'CONSULTATION_MEASURE', 'CONSULTATION_CONFIG'];

export const consultationGuard: CanActivateFn = () => {
  const denied = inject(Router).createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(
    map(user => consultationPermissions.some(permission => user.permissions.includes(permission)) || denied),
    catchError(() => of(denied)),
  );
};
