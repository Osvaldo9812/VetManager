import {TestBed} from '@angular/core/testing';
import {signal} from '@angular/core';
import {of,throwError} from 'rxjs';
import {PurchasesPage} from './purchases';
import {PurchaseApi,PurchaseDetail} from '../../services/purchase-api';
import {AuthService} from '../../services/auth-service';
import {NgForm} from '@angular/forms';

describe('Compras',()=>{
 const identity=signal({permissions:['PURCHASE_READ']});
 const detail={order:{id:'1',state:'SUBMITTED',version:2,supplier:'Proveedor ficticio',currency:'MXN'},lines:[],receipts:[],returns:[],events:[],orderedCost:'0',receivedCost:'0',returnedCost:'0'} as unknown as PurchaseDetail;
 let calls:unknown[][];
 beforeEach(()=>{
  identity.set({permissions:['PURCHASE_READ']});calls=[];
  TestBed.configureTestingModule({providers:[
   {provide:AuthService,useValue:{user:identity}},
   {provide:PurchaseApi,useValue:{context:()=>of({suppliers:[],products:[],today:'2026-11-05',zone:'America/Mexico_City'}),orders:()=>of([]),suppliers:()=>of([]),
    receive:(...args:unknown[])=>{calls.push(args);return throwError(()=>new Error('La orden cambió.'));}}},
  ]});
 });
 it('muestra el catálogo sin acciones de escritura al lector',()=>{
  const fixture=TestBed.createComponent(PurchasesPage);fixture.detectChanges();
  expect(fixture.nativeElement.textContent).toContain('Compras y proveedores');
  expect(fixture.nativeElement.textContent).not.toContain('Nueva orden');
  expect(fixture.nativeElement.textContent).not.toContain('Nuevo proveedor');
 });
 it('conserva clave y versión para reintentar una recepción fallida',()=>{
  identity.set({permissions:['PURCHASE_READ','PURCHASE_RECEIVE']});
  const page=TestBed.createComponent(PurchasesPage).componentInstance;page.detail=detail;
  page.addReceipt();page.receiptLines[0]={orderLineId:'8',quantity:'1.000001',unitCost:'2.5',batchCode:'L1',expiresAt:'2027-01-01'};
  page.receiptReason='Entrega';const key=page.receiptKey;
  page.receive({invalid:false} as NgForm);page.receive({invalid:false} as NgForm);
  expect(calls.length).toBe(2);expect(calls[0][1]).toBe(key);expect(calls[1][1]).toBe(key);
  expect(calls[1][2]).toBe(2);expect(page.receiptLines[0].quantity).toBe('1.000001');
 });
 it('no deduce cantidades ni costos de recepción y devuelve desde el origen explícito',()=>{
  const page=TestBed.createComponent(PurchasesPage).componentInstance;
  page.addReceipt();expect(page.receiptLines[0].quantity).toBe('');expect(page.receiptLines[0].unitCost).toBe('');
  page.receiptLines[0].orderLineId='8';page.receiptLines[0].batchCode='ANTERIOR';page.receiptChanged(0);
  expect(page.receiptLines[0].batchCode).toBeNull();
  page.addReturn();expect(page.returnLines[0].receiptLineId).toBe('');expect(page.returnLines[0].quantity).toBe('');
 });
});
