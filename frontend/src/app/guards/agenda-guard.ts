import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from '../services/auth-service';

export const agendaGuard: CanActivateFn = route => {
  const router = inject(Router);
  const denied = router.createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(map(user => {
    if (route.data['settings']) return user.permissions.includes('AGENDA_CONFIG') || denied;
    if (user.permissions.includes('AGENDA_READ')) return true;
    return user.permissions.includes('AGENDA_CONFIG') ? router.createUrlTree(['/agenda/configuracion']) : denied;
  }), catchError(() => of(denied)));
};
