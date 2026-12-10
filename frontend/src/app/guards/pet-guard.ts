import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from '../services/auth-service';

export const petGuard: CanActivateFn = route => {
  const denied = inject(Router).createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(
    map(user => ((user.permissions.includes('PETS_READ') || user.permissions.includes('PETS_READ_ASSIGNED'))
      && (!route.data['write'] || user.permissions.includes('PETS_WRITE'))) || denied),
    catchError(() => of(denied)),
  );
};
