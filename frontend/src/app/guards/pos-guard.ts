import {inject} from '@angular/core';import {CanActivateFn,Router} from '@angular/router';import {catchError,map,of} from 'rxjs';import {AuthService} from '../services/auth-service';
export const posGuard:CanActivateFn=route=>{
 const denied=inject(Router).createUrlTree(['/acceso-restringido']);const permission=route.data['cash']?'CASH_READ':'SALE_READ';
 return inject(AuthService).syncIdentity().pipe(map(user=>user.permissions.includes(permission)||denied),catchError(()=>of(denied)));
};
