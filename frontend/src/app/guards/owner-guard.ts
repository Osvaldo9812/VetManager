import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from '../services/auth-service';

export const ownerGuard: CanActivateFn = route => {
  const denied = inject(Router).createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(
    map(user => (user.permissions.includes('OWNERS_READ')
      && (!route.data['write'] || user.permissions.includes('OWNERS_WRITE'))) || denied),
    catchError(() => of(denied)),
  );
};
