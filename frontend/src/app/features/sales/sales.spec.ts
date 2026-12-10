import {TestBed} from '@angular/core/testing';import {signal} from '@angular/core';import {provideRouter} from '@angular/router';import {of,throwError} from 'rxjs';import {NgForm} from '@angular/forms';
import {SalesPage} from './sales';import {PosApi,SaleDetail} from '../../services/pos-api';import {AuthService} from '../../services/auth-service';
describe('Punto de venta',()=>{
 const identity=signal({id:'1',permissions:['SALE_READ']});let calls:unknown[][];
 beforeEach(()=>{identity.set({id:'1',permissions:['SALE_READ']});calls=[];TestBed.configureTestingModule({providers:[provideRouter([]),
  {provide:AuthService,useValue:{user:identity}},{provide:PosApi,useValue:{
   salesContext:()=>of({products:[],services:[],methods:[],current:{id:'4'},currency:'MXN'}),sales:()=>of([]),
   checkout:(...args:unknown[])=>{calls.push(args);return throwError(()=>new Error('Conflicto de prueba'));},
  }},
 ]});});
 it('oculta escritura y configuración a una cuenta lectora',()=>{
  const f=TestBed.createComponent(SalesPage);f.detectChanges();const text=f.nativeElement.textContent;
  expect(text).toContain('Punto de venta');expect(text).not.toContain('Nueva venta');expect(text).not.toContain('Nuevo servicio');
 });
 it('conserva clave, pagos y versión cuando falla el cobro',()=>{
  const page=TestBed.createComponent(SalesPage).componentInstance;
  page.detail={sale:{id:'1',version:2}} as unknown as SaleDetail;
  page.payments=[{methodId:'1',amount:'10.25',tendered:'20',reference:null}];const key=page.payKey;
  page.checkout({invalid:false} as NgForm);page.checkout({invalid:false} as NgForm);
  expect(calls.length).toBe(2);expect(calls[0][1]).toBe(key);expect(calls[1][1]).toBe(key);expect(calls[1][2]).toBe(2);
  expect(page.payments[0].amount).toBe('10.25');expect(page.detail.sale.version).toBe(2);
 });
 it('exige captura explícita y no presume aptitud de una devolución',()=>{
  const p=TestBed.createComponent(SalesPage).componentInstance;p.start();p.add('PRODUCT','1');
  expect(p.cart[0].quantity).toBe('');p.addReturn();
  expect(p.physicalReturns[0].received).toBe('');expect(p.physicalReturns[0].restock).toBe('0');expect(p.physicalReturns[0].fit).toBe(false);
 });
});
