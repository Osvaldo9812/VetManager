import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { RBAC_READ } from '../models/rbac';
import { AuthService } from '../services/auth-service';

export const rbacGuard: CanActivateFn = () => {
  const router = inject(Router);
  const denied = router.createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(
    map(user => RBAC_READ.some(permission => user.permissions.includes(permission)) || denied),
    catchError(() => of(denied)),
  );
};
