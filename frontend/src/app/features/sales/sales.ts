import {DecimalPatterns,DecimalValidator} from '../../shared/validation/decimal-validator';
import {DatePipe,JsonPipe} from '@angular/common';import {ChangeDetectionStrategy,ChangeDetectorRef,Component,DestroyRef,inject} from '@angular/core';import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {FormsModule,NgForm} from '@angular/forms';import {RouterLink} from '@angular/router';import {MatButtonModule} from '@angular/material/button';import {MatCardModule} from '@angular/material/card';import {MatFormFieldModule} from '@angular/material/form-field';import {MatInputModule} from '@angular/material/input';
import {finalize,Observable} from 'rxjs';import {AuthService} from '../../services/auth-service';import {PosApi,SaleContext,SaleDetail,Sale,CartItem,PaymentInput,PhysicalReturn,ServiceOption,ProductOption} from '../../services/pos-api';
@Component({imports:[DecimalValidator,DatePipe,JsonPipe,FormsModule,RouterLink,MatButtonModule,MatCardModule,MatFormFieldModule,MatInputModule],templateUrl:'./sales.html',styleUrl:'./sales.scss',changeDetection:ChangeDetectionStrategy.OnPush})
export class SalesPage{
 private readonly api=inject(PosApi);private readonly auth=inject(AuthService);private readonly destroy=inject(DestroyRef);private readonly changes=inject(ChangeDetectorRef);
 context?:SaleContext;detail?:SaleDetail;sales:Sale[]=[];customers:{id:string;name:string}[]=[];pets:{id:string;name:string}[]=[];
 busy=false;error='';notice='';catalogQuery='';customerQuery='';query='';state='';page=0;more=false;
 editing=false;editId:string|null=null;editVersion=0;ownerId='';petId='';reason='';cart:CartItem[]=[];
 payments:PaymentInput[]=[];physicalReturns:PhysicalReturn[]=[];refundReason='';cancelReason='';
 saveKey=this.uuid();payKey=this.uuid();refundKey=this.uuid();cancelKey=this.uuid();
 priceProduct:string|null=null;priceValue='';priceVersion=0;priceReason='';
 serviceId:string|null=null;serviceEditing=false;service={code:'',name:'',price:'',active:true,expectedVersion:0,reason:''};
 readonly moneyPattern=DecimalPatterns.amount;readonly quantityPattern=DecimalPatterns.quantity;
 readonly states:Record<string,string>={PENDING:'Pendiente',PAID:'Pagada',REFUNDED:'Reembolsada',CANCELLED:'Cancelada'};
 constructor(){this.loadContext();this.loadHistory();}
 uuid(){return crypto.randomUUID();}can(permission:string){return this.auth.user()?.permissions.includes(permission)??false;}
 start():void{this.editing=true;this.editId=null;this.editVersion=0;this.ownerId='';this.petId='';this.cart=[];this.reason='';this.pets=[];this.saveKey=this.uuid();}
 add(kind:'PRODUCT'|'SERVICE',id:string):void{
  if(!this.editing)this.start();if(this.cart.some(i=>i.kind===kind&&i.catalogId===id))return;
  this.cart.push({kind,catalogId:id,quantity:'',discount:'0',discountReason:'',prescriptionReference:'',prescriptionChecked:false});this.saveKey=this.uuid();
 }
 remove(index:number){this.cart.splice(index,1);this.saveKey=this.uuid();}
 itemName(item:CartItem){return item.kind==='PRODUCT'?this.context?.products.find(p=>p.id===item.catalogId)?.name??this.detail?.items.find(l=>l.productId===item.catalogId)?.name:'Servicio '+(this.context?.services.find(s=>s.id===item.catalogId)?.name??this.detail?.items.find(l=>l.serviceId===item.catalogId)?.name??item.catalogId);}
 requiresPrescription(item:CartItem){return item.kind==='PRODUCT'&&this.context?.products.find(p=>p.id===item.catalogId)?.requiresPrescription;}
 edit():void{
  if(!this.detail)return;const d=this.detail;this.editing=true;this.editId=d.sale.id;this.editVersion=d.sale.version;this.ownerId=d.sale.ownerId??'';this.petId=d.sale.petId??'';this.reason='';
  this.cart=d.items.map(l=>({kind:l.kind,catalogId:l.productId??l.serviceId!,quantity:l.quantity,discount:l.discount,discountReason:l.discountReason??'',prescriptionReference:l.prescriptionReference??'',prescriptionChecked:l.prescriptionChecked}));
  this.saveKey=this.uuid();if(this.ownerId)this.loadPets(false);
 }
 searchCustomers():void{this.api.customers(this.customerQuery).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:v=>{this.customers=v;this.changes.markForCheck();},error:e=>this.fail(e)});}
 ownerChanged(){this.saveKey=this.uuid();this.petId='';this.loadPets(true);}
 private loadPets(reset:boolean):void{
  if(reset)this.pets=[];if(!this.ownerId)return;const owner=this.ownerId;
  this.api.pets(owner).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:v=>{if(this.ownerId===owner)this.pets=v;this.changes.markForCheck();},error:e=>this.fail(e)});
 }
 save(form:NgForm):void{
  if(form.invalid||!this.cart.length)return;
  this.run(this.api.saveSale(this.editId,{operationId:this.saveKey,expectedVersion:this.editVersion,ownerId:this.ownerId||null,petId:this.petId||null,reason:this.reason,items:this.cart}),d=>{
   this.editing=false;this.show(d);this.loadHistory();this.notice='Venta pendiente guardada. Total calculado por el servidor; sin cobros ni salidas.';
  });
 }
 open(id:string):void{this.run(this.api.sale(id),d=>this.show(d));}
 reload(){if(this.detail)this.open(this.detail.sale.id);this.loadContext();}
 private show(d:SaleDetail):void{this.detail=d;this.payments=[];this.physicalReturns=[];this.refundReason='';this.cancelReason='';this.payKey=this.uuid();this.refundKey=this.uuid();this.cancelKey=this.uuid();}
 addPayment(){this.payments.push({methodId:'',amount:'',tendered:null,reference:null});this.payKey=this.uuid();}
 paymentChanged(index:number){this.payments[index].tendered=null;this.payments[index].reference=null;this.payKey=this.uuid();}
 cashMethod(id:string){return this.context?.methods.find(m=>m.id===id)?.cash??false;}
 removePayment(index:number){this.payments.splice(index,1);this.payKey=this.uuid();}
 checkout(form:NgForm):void{
  if(!this.detail||!this.context?.current||form.invalid)return;
  this.run(this.api.checkout(this.detail.sale.id,this.payKey,this.detail.sale.version,this.context.current.id,this.payments),d=>{
   this.show(d);this.loadHistory();this.loadContext();this.notice='Venta y pagos confirmados junto con el inventario.';
  });
 }
 cancel(form:NgForm){if(!this.detail||form.invalid)return;this.run(this.api.cancel(this.detail.sale.id,this.cancelKey,this.detail.sale.version,this.cancelReason),d=>{this.show(d);this.loadHistory();this.notice='Venta pendiente cancelada.';});}
 addReturn(){this.physicalReturns.push({allocationId:'',received:'',restock:'0',fit:false});this.refundKey=this.uuid();}
 removeReturn(index:number){this.physicalReturns.splice(index,1);this.refundKey=this.uuid();}
 refund(form:NgForm):void{
  if(!this.detail||!this.context?.current||form.invalid)return;
  this.run(this.api.refund(this.detail.sale.id,this.refundKey,this.detail.sale.version,this.context.current.id,this.refundReason,this.physicalReturns),d=>{
   this.show(d);this.loadHistory();this.loadContext();this.notice='Reversa total registrada con los métodos originales y devolución física explícita.';
  });
 }
 configurePrice(p:ProductOption){this.priceProduct=p.id;this.priceValue=p.price??'';this.priceVersion=p.version;this.priceReason='';}
 savePrice(form:NgForm){if(!this.priceProduct||form.invalid)return;this.run(this.api.price(this.priceProduct,this.priceValue,this.priceVersion,this.priceReason),()=>{this.priceProduct=null;this.loadContext();this.notice='Precio de venta guardado.';});}
 configureService(s:ServiceOption|null){this.serviceEditing=true;this.serviceId=s?.id??null;this.service=s?{code:s.code,name:s.name,price:s.price,active:s.active,expectedVersion:s.version,reason:''}:{code:'',name:'',price:'',active:true,expectedVersion:0,reason:''};}
 saveService(form:NgForm){if(form.invalid)return;this.run(this.api.service(this.serviceId,this.service),()=>{this.serviceEditing=false;this.loadContext();this.notice='Servicio guardado.';});}
 searchCatalog(){this.loadContext();}
 private loadContext():void{const q=this.catalogQuery;this.api.salesContext(q).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:c=>{if(q===this.catalogQuery)this.context=c;this.changes.markForCheck();},error:e=>this.fail(e)});}
 filter(){this.page=0;this.loadHistory();}pageBy(delta:number){this.page+=delta;this.loadHistory();}
 private loadHistory(){const q=this.query,state=this.state,page=this.page;this.api.sales(q,state,page).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:v=>{if(q===this.query&&state===this.state&&page===this.page){this.sales=v.slice(0,20);this.more=v.length>20;}this.changes.markForCheck();},error:e=>this.fail(e)});}
 print(){window.print();}
 private fail(e:Error){this.error=e.message;this.changes.markForCheck();}
 private run<T>(request:Observable<T>,done:(v:T)=>void){if(this.busy)return;this.busy=true;this.error='';this.notice='';request.pipe(takeUntilDestroyed(this.destroy),finalize(()=>{this.busy=false;this.changes.markForCheck();})).subscribe({next:done,error:e=>this.fail(e)});}
}
