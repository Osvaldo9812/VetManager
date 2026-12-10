import {inject} from '@angular/core';
import {CanActivateFn,Router} from '@angular/router';
import {catchError,map,of} from 'rxjs';
import {AuthService} from '../services/auth-service';

export const surgeryGuard:CanActivateFn=()=>{
  const denied=inject(Router).createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(map(user=>user.permissions.includes('SURGERY_READ')||denied),
    catchError(()=>of(denied)));
};
