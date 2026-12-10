import {TestBed} from '@angular/core/testing';import {signal} from '@angular/core';import {of,throwError} from 'rxjs';import {NgForm} from '@angular/forms';
import {BillingPage} from './billing';import {BillingApi,FiscalDetail} from '../../services/billing-api';import {AuthService} from '../../services/auth-service';
describe('Facturación de pruebas',()=>{
 let calls:unknown[][];const identity=signal({permissions:['BILLING_READ']});
 beforeEach(()=>{calls=[];identity.set({permissions:['BILLING_READ']});TestBed.configureTestingModule({providers:[
  {provide:AuthService,useValue:{user:identity}},{provide:BillingApi,useValue:{
   context:()=>of({provider:'LOCAL_TEST_NO_FISCAL_VALUE',environment:'TEST',enabled:true,productionReady:false,notice:'PRUEBAS LOCALES SIN VALIDEZ FISCAL',issuer:null,catalogs:{release:'SAT',c_RegimenFiscal:[],c_UsoCFDI:[],c_FormaPago:[],c_ObjetoImp:[]}}),
   clients:()=>of([]),invoices:()=>of([]),sales:()=>of([]),
   sale:()=>of({id:'1',ownerId:'1',currency:'MXN',total:'116',items:[{id:'2',name:'Concepto ficticio',quantity:'1',total:'116'}]}),
   command:(...args:unknown[])=>{calls.push(args);return throwError(()=>new Error('Solicitud incierta'));},
  }},
 ]});});
 it('identifica el entorno de prueba sin ofrecer configurar secretos ni escritura a un lector',()=>{
  const f=TestBed.createComponent(BillingPage);f.detectChanges();const text=f.nativeElement.textContent;
  expect(text).toContain('ENTORNO DE PRUEBAS');expect(text).toContain('SIN VALIDEZ FISCAL');
  expect(text).not.toContain('Nuevo perfil fiscal');expect(f.nativeElement.querySelector('input[type=password]')).toBeNull();
 });
 it('no asigna automáticamente claves ni impuestos y exige renovar la revisión al cambiar datos',()=>{
  const p=TestBed.createComponent(BillingPage).componentInstance;p.prepare('1');
  expect(p.concepts[0].productServiceKey).toBe('');expect(p.concepts[0].unitValue).toBe('');expect(p.concepts[0].taxes).toEqual([]);
  p.reviewed=true;p.changed();expect(p.reviewed).toBe(false);
 });
 it('conserva la clave para reintentar y distingue UUID fiscal de identificador interno',()=>{
  const p=TestBed.createComponent(BillingPage).componentInstance;
  p.detail={invoice:{id:'1',version:2,state:'DRAFT',environment:'TEST',uuid:null,requestKey:'interna'},operations:[],documents:[],events:[],snapshot:{}} as unknown as FiscalDetail;
  p.commandReason='Prueba';const key=p.commandKey;p.command('stamp',{invalid:false} as NgForm);p.command('stamp',{invalid:false} as NgForm);
  expect(calls[0][2]).toBe(key);expect(calls[1][2]).toBe(key);expect(calls[1][3]).toBe(2);
  expect(p.labels['TEST_VALIDATED']).toContain('NO timbrado');expect(p.detail.invoice.uuid).toBeNull();
 });
});
