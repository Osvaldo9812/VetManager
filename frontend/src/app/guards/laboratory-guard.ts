import {inject} from '@angular/core';
import {CanActivateFn,Router} from '@angular/router';
import {catchError,map,of} from 'rxjs';
import {AuthService} from '../services/auth-service';

export const laboratoryGuard:CanActivateFn=()=>{
  const denied=inject(Router).createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(
    map(user=>user.permissions.some(permission=>permission==='LAB_READ'||permission==='LAB_CONFIG')||denied),
    catchError(()=>of(denied)));
};
