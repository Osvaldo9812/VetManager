import {DecimalPatterns,DecimalValidator} from '../../shared/validation/decimal-validator';
import {DatePipe} from '@angular/common';
import {ChangeDetectionStrategy,ChangeDetectorRef,Component,DestroyRef,inject} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {FormsModule,NgForm} from '@angular/forms';
import {MatButtonModule} from '@angular/material/button';
import {MatCardModule} from '@angular/material/card';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatInputModule} from '@angular/material/input';
import {finalize,Observable} from 'rxjs';
import {AuthService} from '../../services/auth-service';
import {Allocation,InventoryApi,InventoryContext,InventoryDetail,Movement,OutPurpose,Product,ProductInput,ProductState,StockAlert,Supplier,SupplierInput} from '../../services/inventory-api';

@Component({
  imports:[DecimalValidator,DatePipe,FormsModule,MatButtonModule,MatCardModule,MatFormFieldModule,MatInputModule],
  templateUrl:'./inventory.html',styleUrl:'./inventory.scss',changeDetection:ChangeDetectionStrategy.OnPush,
})
export class InventoryPage{
  private readonly api=inject(InventoryApi);
  private readonly auth=inject(AuthService);
  private readonly destroy=inject(DestroyRef);
  private readonly changes=inject(ChangeDetectorRef);
  context?:InventoryContext;
  detail?:InventoryDetail;
  products:Product[]=[];
  alerts:StockAlert[]=[];
  movements:Movement[]=[];
  lastOperation:Movement[]=[];
  suggestions:Allocation[]=[];
  query='';state:ProductState='ACTIVE';page=0;more=false;movementPage=0;moreMovements=false;
  historyProduct='';historyBatch='';alertDays=30;busy=false;error='';notice='';
  editing=false;editingId:string|null=null;
  product:ProductInput=this.blankProduct();
  batch={code:'',expiresAt:''};
  entry={batchId:'',supplierId:'',quantity:'',reason:''};
  out={batchId:'',purpose:'CONSUMPTION' as OutPurpose,quantity:'',reason:''};
  adjustment={batchId:'',counted:'',reason:'',expectedVersion:0,observed:''};
  entryKey=this.uuid();outKey=this.uuid();adjustmentKey=this.uuid();
  category='';
  presentation={name:'',unit:'',unitsPerPackage:''};
  supplierId:string|null=null;
  supplier:SupplierInput={name:'',phone:'',email:'',address:'',active:true,version:0,reason:''};
  readonly types:Record<string,string>={ENTRY:'Entrada',SALE:'Salida por venta',CONSUMPTION:'Consumo interno',DISPOSAL:'Baja física',
    ADJUSTMENT:'Ajuste de conteo',CLINICAL:'Aplicación clínica'};
  readonly alertTypes:Record<string,string>={LOW_STOCK:'Existencias bajo mínimo',EXPIRED:'Lote vencido',EXPIRING:'Próxima caducidad'};
  readonly decimalPattern=DecimalPatterns.quantity;

  constructor(){this.loadContext();this.loadProducts();this.loadAlerts();this.loadMovements();}
  canCatalog(){return this.has('INVENTORY_CATALOG');}
  canMove(){return this.has('INVENTORY_MOVE');}
  canAdjust(){return this.has('INVENTORY_ADJUST');}
  canExport(){return this.has('INVENTORY_EXPORT');}
  uuid(){return crypto.randomUUID();}
  expired(date:string|null){return !!date&&!!this.context&&date<this.context.today;}
  selectedAdjustment(){return this.detail?.batches.find(batch=>batch.id===this.adjustment.batchId);}
  adjustmentSelected():void{
    const batch=this.selectedAdjustment();
    this.adjustment={batchId:this.adjustment.batchId,counted:'',reason:'',expectedVersion:batch?.version??0,observed:batch?.quantity??''};
    this.adjustmentKey=this.uuid();
  }
  start(product:Product|null=null):void{
    this.editingId=product?.id??null;
    this.product=product?{sku:product.sku,name:product.name,unit:product.unit,minimum:product.minimum,lotControlled:product.lotControlled,
      requiresPrescription:product.requiresPrescription,active:product.active,categoryId:product.categoryId,presentationId:product.presentationId,
      medication:product.medication??null,version:product.version,reason:''}:this.blankProduct();
    this.editing=true;this.error='';
  }
  presentationChanged():void{
    const presentation=this.context?.presentations.find(item=>item.id===this.product.presentationId);
    if(presentation)this.product.unit=presentation.unit;
  }
  saveProduct(form:NgForm):void{
    if(form.invalid)return;
    const input={...this.product,categoryId:this.product.categoryId||null,presentationId:this.product.presentationId||null};
    this.run(this.api.save(input,this.editingId),product=>{
      this.editing=false;this.notice='Producto guardado con auditoría.';this.loadProducts();this.loadAlerts();this.openAfter(product.id);
    });
  }
  open(id:string):void{this.run(this.api.get(id),detail=>this.show(detail,true));}
  reload():void{if(this.detail)this.open(this.detail.product.id);}
  createBatch(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const id=this.detail.product.id;
    this.run(this.api.batch(id,this.batch.code,this.batch.expiresAt),()=>{this.batch={code:'',expiresAt:''};this.notice='Lote propio registrado.';this.openAfter(id);});
  }
  recordEntry(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const id=this.detail.product.id;
    this.run(this.api.entry(this.entryKey,id,this.entry.batchId||null,this.entry.supplierId||null,this.entry.quantity,this.entry.reason),value=>{
      this.lastOperation=value;this.entry={batchId:'',supplierId:'',quantity:'',reason:''};this.entryKey=this.uuid();
      this.notice='Entrada registrada.';this.refreshStock(id);
    });
  }
  recordOut(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const id=this.detail.product.id;
    this.run(this.api.out(this.outKey,id,this.out.batchId||null,this.out.purpose,this.out.quantity,this.out.reason),value=>{
      this.lastOperation=value;this.out={batchId:'',purpose:'CONSUMPTION',quantity:'',reason:''};this.outKey=this.uuid();this.suggestions=[];
      this.notice='Salida registrada.';this.refreshStock(id);
    });
  }
  suggest():void{
    if(!this.detail||!this.out.quantity)return;
    this.run(this.api.fefo(this.detail.product.id,this.out.quantity),value=>{this.suggestions=value;});
  }
  outChanged():void{this.outKey=this.uuid();this.suggestions=[];}
  recordAdjustment(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const batch=this.selectedAdjustment();if(!batch)return;
    const id=this.detail.product.id;
    this.run(this.api.adjust(this.adjustmentKey,id,batch.id,this.adjustment.counted,this.adjustment.expectedVersion,this.adjustment.reason),value=>{
      this.lastOperation=value;this.adjustment={batchId:'',counted:'',reason:'',expectedVersion:0,observed:''};this.adjustmentKey=this.uuid();
      this.notice='Conteo ajustado con movimiento compensatorio.';this.refreshStock(id);
    });
  }
  saveCategory(form:NgForm):void{
    if(form.invalid)return;
    this.run(this.api.category(this.category),()=>{this.category='';this.notice='Categoría registrada.';this.loadContext();});
  }
  savePresentation(form:NgForm):void{
    if(form.invalid)return;
    this.run(this.api.presentation(this.presentation.name,this.presentation.unit,this.presentation.unitsPerPackage),()=>{
      this.presentation={name:'',unit:'',unitsPerPackage:''};this.notice='Presentación registrada.';this.loadContext();
    });
  }
  editSupplier(supplier:Supplier|null):void{
    this.supplierId=supplier?.id??null;
    this.supplier=supplier?{name:supplier.name,phone:supplier.phone??'',email:supplier.email??'',address:supplier.address??'',
      active:supplier.active,version:supplier.version,reason:''}:{name:'',phone:'',email:'',address:'',active:true,version:0,reason:''};
  }
  saveSupplier(form:NgForm):void{
    if(form.invalid)return;
    this.run(this.api.supplier(this.supplier,this.supplierId),()=>{this.editSupplier(null);this.notice='Proveedor guardado.';this.loadContext();});
  }
  export():void{
    this.run(this.api.export(this.query,this.state),blob=>{
      const url=URL.createObjectURL(blob),link=document.createElement('a');link.href=url;link.download='inventario.csv';link.click();
      setTimeout(()=>URL.revokeObjectURL(url),1000);
    });
  }
  filter():void{this.page=0;this.loadProducts();}
  pageBy(delta:number):void{this.page+=delta;this.loadProducts();}
  filterMovements():void{this.movementPage=0;this.loadMovements();}
  movementsBy(delta:number):void{this.movementPage+=delta;this.loadMovements();}
  loadAlerts():void{
    if(!Number.isInteger(this.alertDays)||this.alertDays<0||this.alertDays>365)return;
    this.api.alerts(this.alertDays).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:value=>{this.alerts=value;this.changes.markForCheck();},error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }
  private refreshStock(id:string):void{this.openAfter(id);this.loadProducts();this.loadAlerts();this.loadMovements();}
  private openAfter(id:string):void{
    this.api.get(id).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:value=>{this.show(value,false);this.changes.markForCheck();},error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }
  private show(detail:InventoryDetail,reset:boolean):void{
    this.detail=detail;
    if(reset){
      this.entry={batchId:'',supplierId:'',quantity:'',reason:''};this.out={batchId:'',purpose:'CONSUMPTION',quantity:'',reason:''};
      this.adjustment={batchId:'',counted:'',reason:'',expectedVersion:0,observed:''};this.entryKey=this.uuid();this.outKey=this.uuid();this.adjustmentKey=this.uuid();
      this.suggestions=[];this.batch={code:'',expiresAt:''};
    }
  }
  private loadContext():void{
    this.api.context().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:value=>{this.context=value;this.changes.markForCheck();},error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }
  private loadProducts():void{
    const query=this.query,state=this.state,page=this.page;
    this.api.products(query,state,page).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:value=>{if(this.query===query&&this.state===state&&this.page===page){this.more=value.length>20;this.products=value.slice(0,20);}this.changes.markForCheck();},
      error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }
  private loadMovements():void{
    const page=this.movementPage,product=this.historyProduct,batch=this.historyBatch;
    this.api.movements(page,product||undefined,batch||undefined).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:value=>{if(this.movementPage===page&&this.historyProduct===product&&this.historyBatch===batch){this.moreMovements=value.length>20;this.movements=value.slice(0,20);}this.changes.markForCheck();},
      error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }
  private blankProduct():ProductInput{
    return {sku:'',name:'',unit:'',minimum:'0',lotControlled:true,requiresPrescription:false,active:true,categoryId:null,presentationId:null,version:0,reason:''};
  }
  private has(permission:string){return this.auth.user()?.permissions.includes(permission)??false;}
  private run<T>(request:Observable<T>,done:(value:T)=>void):void{
    if(this.busy)return;this.busy=true;this.error='';this.notice='';
    request.pipe(takeUntilDestroyed(this.destroy),finalize(()=>{this.busy=false;this.changes.markForCheck();}))
      .subscribe({next:done,error:failure=>{this.error=failure.message;}});
  }
}
