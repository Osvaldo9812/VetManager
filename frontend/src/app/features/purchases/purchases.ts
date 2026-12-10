import {DecimalPatterns,DecimalValidator} from '../../shared/validation/decimal-validator';
import {DatePipe,JsonPipe} from '@angular/common';
import {ChangeDetectionStrategy,ChangeDetectorRef,Component,DestroyRef,inject} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {FormsModule,NgForm} from '@angular/forms';
import {MatButtonModule} from '@angular/material/button';
import {MatCardModule} from '@angular/material/card';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatInputModule} from '@angular/material/input';
import {finalize,Observable} from 'rxjs';
import {AuthService} from '../../services/auth-service';
import {Supplier,SupplierInput} from '../../services/inventory-api';
import {OrderLineInput,ProductOption,PurchaseApi,PurchaseContext,PurchaseDetail,PurchaseOrder,ReceiptInput,ReturnInput} from '../../services/purchase-api';
@Component({
 imports:[DecimalValidator,DatePipe,JsonPipe,FormsModule,MatButtonModule,MatCardModule,MatFormFieldModule,MatInputModule],
 templateUrl:'./purchases.html',styleUrl:'./purchases.scss',changeDetection:ChangeDetectionStrategy.OnPush,
})
export class PurchasesPage{
 private readonly api=inject(PurchaseApi);private readonly auth=inject(AuthService);
 private readonly destroy=inject(DestroyRef);private readonly changes=inject(ChangeDetectorRef);
 readonly states=['DRAFT','SUBMITTED','PARTIALLY_RECEIVED','RECEIVED','CANCELLED'];
 readonly labels:Record<string,string>={DRAFT:'Borrador',SUBMITTED:'Enviada',PARTIALLY_RECEIVED:'Recibida parcialmente',RECEIVED:'Recibida',CANCELLED:'Cancelada'};
 readonly decimalPattern=DecimalPatterns.quantity;
 context?:PurchaseContext;orders:PurchaseOrder[]=[];detail?:PurchaseDetail;
 query='';state='';supplierFilter='';page=0;more=false;productQuery='';products:ProductOption[]=[];
 supplierQuery='';supplierState='ALL';supplierPage=0;moreSuppliers=false;suppliers:Supplier[]=[];
 busy=false;error='';notice='';editing=false;editId:string|null=null;editVersion=0;
 draft={supplierId:'',currency:'MXN',notes:'',lines:[] as OrderLineInput[]};
 draftKey=this.uuid();receiptKey=this.uuid();returnKey=this.uuid();changeKey=this.uuid();
 changeReason='';receiptReason='';returnReason='';
 receiptLines:ReceiptInput[]=[];returnLines:ReturnInput[]=[];
 supplierId:string|null=null;supplierEditing=false;
 supplier:SupplierInput={name:'',phone:'',email:'',address:'',active:true,version:0,reason:''};
 constructor(){this.loadContext();this.loadOrders();this.loadSuppliers();}
 uuid(){return crypto.randomUUID();}
 canWrite(){return this.has('PURCHASE_WRITE');}canReceive(){return this.has('PURCHASE_RECEIVE');}
 canReturn(){return this.has('PURCHASE_RETURN');}canSupplier(){return this.has('SUPPLIERS_WRITE');}
 private has(permission:string){return this.auth.user()?.permissions.includes(permission)??false;}
 editable(){return this.detail?.order.state==='DRAFT';}
 receivable(){return ['SUBMITTED','PARTIALLY_RECEIVED'].includes(this.detail?.order.state??'');}
 cancellable(){return ['DRAFT','SUBMITTED','PARTIALLY_RECEIVED'].includes(this.detail?.order.state??'');}
 start():void{
  this.editId=null;this.editVersion=0;this.draft={supplierId:'',currency:'MXN',notes:'',lines:[]};this.draftKey=this.uuid();this.editing=true;
 }
 edit():void{
  if(!this.detail)return;const d=this.detail;
  this.editId=d.order.id;this.editVersion=d.order.version;
  this.draft={supplierId:d.order.supplierId,currency:d.order.currency,notes:d.order.notes,
   lines:d.lines.map(l=>({productId:l.productId,quantity:l.quantity,unitCost:l.unitCost}))};
  this.draftKey=this.uuid();this.editing=true;
 }
 addProduct(product:ProductOption):void{
  if(this.draft.lines.some(l=>l.productId===product.id))return;
  this.draft.lines.push({productId:product.id,quantity:'',unitCost:''});this.draftKey=this.uuid();
 }
 productName(id:string){return this.products.find(p=>p.id===id)?.name??this.detail?.lines.find(l=>l.productId===id)?.product??'Producto #'+id;}
 productUnit(id:string){return this.products.find(p=>p.id===id)?.unit??this.detail?.lines.find(l=>l.productId===id)?.unit??'';}
 removeLine(index:number){this.draft.lines.splice(index,1);this.draftKey=this.uuid();}
 save(form:NgForm):void{
  if(form.invalid||!this.draft.lines.length)return;
  this.run(this.api.save(this.editId,{...this.draft,operationId:this.draftKey,expectedVersion:this.editVersion}),d=>{
   this.editing=false;this.draftKey=this.uuid();this.show(d);this.loadOrders();this.notice='Borrador guardado. El inventario no cambió.';
  });
 }
 open(id:string):void{this.run(this.api.get(id),d=>this.show(d));}
 reload():void{if(this.detail)this.open(this.detail.order.id);}
 private show(d:PurchaseDetail):void{
  this.detail=d;this.receiptLines=[];this.returnLines=[];this.receiptReason='';this.returnReason='';this.changeReason='';
  this.receiptKey=this.uuid();this.returnKey=this.uuid();this.changeKey=this.uuid();
 }
 transition(action:'submit'|'cancel',form:NgForm):void{
  if(!this.detail||form.invalid)return;
  this.run(this.api.transition(this.detail.order.id,action,this.changeKey,this.detail.order.version,this.changeReason),d=>{
   this.show(d);this.loadOrders();this.notice=action==='submit'?'Orden enviada. Sin movimiento de almacén.':'Saldo pendiente cancelado. Se conserva el historial.';
  });
 }
 addReceipt():void{this.receiptLines.push({orderLineId:'',quantity:'',unitCost:'',batchCode:null,expiresAt:null});this.receiptKey=this.uuid();}
 receiptChanged(index:number):void{
  this.receiptLines[index]={orderLineId:this.receiptLines[index].orderLineId,quantity:'',unitCost:'',batchCode:null,expiresAt:null};
  this.receiptKey=this.uuid();
 }
 receiptLine(id:string){return this.detail?.lines.find(l=>l.id===id);}
 receive(form:NgForm):void{
  if(!this.detail||form.invalid||!this.receiptLines.length)return;
  const lines=this.receiptLines.map(l=>({...l,batchCode:l.batchCode||null,expiresAt:l.expiresAt||null}));
  this.run(this.api.receive(this.detail.order.id,this.receiptKey,this.detail.order.version,this.receiptReason,lines),d=>{
   this.show(d);this.loadOrders();this.notice='Recepción confirmada junto con las entradas de inventario.';
  });
 }
 addReturn():void{this.returnLines.push({receiptLineId:'',quantity:''});this.returnKey=this.uuid();}
 returnGoods(form:NgForm):void{
  if(!this.detail||form.invalid||!this.returnLines.length)return;
  this.run(this.api.returnGoods(this.detail.order.id,this.returnKey,this.detail.order.version,this.returnReason,this.returnLines),d=>{
   this.show(d);this.loadOrders();this.notice='Devolución registrada. La orden no se reabre; el stock se retiró del lote original.';
  });
 }
 removeReceipt(index:number){this.receiptLines.splice(index,1);this.receiptKey=this.uuid();}
 removeReturn(index:number){this.returnLines.splice(index,1);this.returnKey=this.uuid();}
 editSupplier(supplier:Supplier|null):void{
  this.supplierId=supplier?.id??null;this.supplierEditing=true;
  this.supplier=supplier?{name:supplier.name,phone:supplier.phone??'',email:supplier.email??'',address:supplier.address??'',
   active:supplier.active,version:supplier.version,reason:''}:{name:'',phone:'',email:'',address:'',active:true,version:0,reason:''};
 }
 saveSupplier(form:NgForm):void{
  if(form.invalid)return;this.run(this.api.supplier(this.supplierId,this.supplier),()=>{
   this.supplierEditing=false;this.loadSuppliers();this.loadContext();this.notice='Proveedor guardado con auditoría.';
  });
 }
 archiveSupplier(form:NgForm):void{
  if(!this.supplierId||form.invalid)return;
  this.run(this.api.archive(this.supplierId,this.supplier.version,this.supplier.reason),()=>{
   this.supplierEditing=false;this.loadSuppliers();this.loadContext();this.notice='Proveedor desactivado. Se conserva su historial.';
  });
 }
 filter(){this.page=0;this.loadOrders();}pageBy(delta:number){this.page+=delta;this.loadOrders();}
 filterSuppliers(){this.supplierPage=0;this.loadSuppliers();}suppliersBy(delta:number){this.supplierPage+=delta;this.loadSuppliers();}
 searchProducts(){this.loadContext(this.productQuery);}
 private loadContext(q=''):void{
  this.api.context(q).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:d=>{this.context=d;this.products=d.products;this.changes.markForCheck();},
   error:e=>{this.error=e.message;this.changes.markForCheck();}});
 }
 private loadOrders():void{
  const q=this.query,state=this.state,supplier=this.supplierFilter,page=this.page;
  this.api.orders(q,state,supplier,page).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:d=>{
   if(q===this.query&&state===this.state&&supplier===this.supplierFilter&&page===this.page){this.orders=d.slice(0,20);this.more=d.length>20;}this.changes.markForCheck();
  },error:e=>{this.error=e.message;this.changes.markForCheck();}});
 }
 private loadSuppliers():void{
  const q=this.supplierQuery,state=this.supplierState,page=this.supplierPage;
  this.api.suppliers(q,state,page).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:d=>{
   if(q===this.supplierQuery&&state===this.supplierState&&page===this.supplierPage){this.suppliers=d.slice(0,20);this.moreSuppliers=d.length>20;}this.changes.markForCheck();
  },error:e=>{this.error=e.message;this.changes.markForCheck();}});
 }
 private run<T>(request:Observable<T>,done:(value:T)=>void):void{
  if(this.busy)return;this.busy=true;this.error='';this.notice='';
  request.pipe(takeUntilDestroyed(this.destroy),finalize(()=>{this.busy=false;this.changes.markForCheck();})).subscribe({next:done,error:e=>this.error=e.message});
 }
}
