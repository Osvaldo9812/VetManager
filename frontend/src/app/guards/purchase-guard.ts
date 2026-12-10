import {inject} from '@angular/core';
import {CanActivateFn,Router} from '@angular/router';
import {catchError,map,of} from 'rxjs';
import {AuthService} from '../services/auth-service';
export const purchaseGuard:CanActivateFn=()=>{
 const denied=inject(Router).createUrlTree(['/acceso-restringido']);
 return inject(AuthService).syncIdentity().pipe(map(user=>user.permissions.includes('PURCHASE_READ')||denied),catchError(()=>of(denied)));
};
