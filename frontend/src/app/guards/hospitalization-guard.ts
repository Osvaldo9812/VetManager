import {inject} from '@angular/core';
import {CanActivateFn,Router} from '@angular/router';
import {catchError,map,of} from 'rxjs';
import {AuthService} from '../services/auth-service';

export const hospitalizationPermissions=['HOSPITALIZATION_READ','HOSPITALIZATION_WRITE','HOSPITALIZATION_CARE','HOSPITALIZATION_CONFIG'];
export const hospitalizationGuard:CanActivateFn=()=>{
  const denied=inject(Router).createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(
    map(user=>hospitalizationPermissions.some(permission=>user.permissions.includes(permission))||denied),
    catchError(()=>of(denied)));
};
