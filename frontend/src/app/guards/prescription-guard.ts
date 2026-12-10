import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError,map,of } from 'rxjs';
import { AuthService } from '../services/auth-service';

export const prescriptionPermissions=['PRESCRIPTION_READ','PRESCRIPTION_WRITE','PRESCRIPTION_CONFIG'];
export const prescriptionGuard:CanActivateFn=()=>{
  const denied=inject(Router).createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(
    map(user=>prescriptionPermissions.some(permission=>user.permissions.includes(permission))||denied),
    catchError(()=>of(denied)));
};
