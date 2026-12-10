import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from '../services/auth-service';

export const preventivePermissions = ['PREVENTIVE_READ', 'PREVENTIVE_WRITE', 'PREVENTIVE_CONFIG'];
export const preventiveGuard: CanActivateFn = () => {
  const denied = inject(Router).createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(
    map(user => preventivePermissions.some(permission => user.permissions.includes(permission)) || denied),
    catchError(() => of(denied)),
  );
};
