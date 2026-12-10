import {TestBed} from '@angular/core/testing';import {signal} from '@angular/core';import {provideRouter} from '@angular/router';import {of,throwError} from 'rxjs';import {NgForm} from '@angular/forms';
import {CashPage} from './cash';import {PosApi,Cut} from '../../services/pos-api';import {AuthService} from '../../services/auth-service';
describe('Caja',()=>{
 let calls:unknown[][];const identity=signal({id:'1',permissions:['CASH_READ']});
 beforeEach(()=>{calls=[];identity.set({id:'1',permissions:['CASH_READ']});TestBed.configureTestingModule({providers:[provideRouter([]),
  {provide:AuthService,useValue:{user:identity}},{provide:PosApi,useValue:{
   cashContext:()=>of({registers:[],methods:[],current:null,currency:'MXN'}),sessions:()=>of([]),
   close:(...args:unknown[])=>{calls.push(args);return throwError(()=>new Error('Turno desactualizado'));},
  }},
 ]});});
 it('no permite cerrar desde la pantalla un turno ajeno',()=>{
  const page=TestBed.createComponent(CashPage).componentInstance;
  page.cut={session:{id:'1',state:'OPEN',cashierId:'2'}} as unknown as Cut;expect(page.ownOpen()).toBe(false);
  page.cut.session.cashierId='1';expect(page.ownOpen()).toBe(true);
 });
 it('conserva conteo, motivo, clave y versión al rechazar un corte desactualizado',()=>{
  const p=TestBed.createComponent(CashPage).componentInstance;p.cut={session:{id:'1',state:'OPEN',cashierId:'1',version:3}} as unknown as Cut;
  p.counted='99.50';p.closeReason='Diferencia revisada';const key=p.closeKey;p.close({invalid:false} as NgForm);
  expect(calls[0]).toEqual(['1',key,3,'99.50','Diferencia revisada']);expect(p.counted).toBe('99.50');expect(p.closeKey).toBe(key);
 });
});
