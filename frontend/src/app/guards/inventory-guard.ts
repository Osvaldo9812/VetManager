import {inject} from '@angular/core';
import {CanActivateFn,Router} from '@angular/router';
import {catchError,map,of} from 'rxjs';
import {AuthService} from '../services/auth-service';
export const inventoryGuard:CanActivateFn=()=>{
  const denied=inject(Router).createUrlTree(['/acceso-restringido']);
  return inject(AuthService).syncIdentity().pipe(map(user=>user.permissions.includes('INVENTORY_READ')||denied),catchError(()=>of(denied)));
};
