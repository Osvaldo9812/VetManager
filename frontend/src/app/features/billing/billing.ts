import {DecimalPatterns} from '../../shared/validation/decimal-validator';
import {DatePipe,JsonPipe} from '@angular/common';import {ChangeDetectionStrategy,ChangeDetectorRef,Component,DestroyRef,inject} from '@angular/core';import {takeUntilDestroyed} from '@angular/core/rxjs-interop';import {FormsModule,NgForm} from '@angular/forms';
import {MatButtonModule} from '@angular/material/button';import {MatCardModule} from '@angular/material/card';import {MatFormFieldModule} from '@angular/material/form-field';import {MatInputModule} from '@angular/material/input';import {finalize,Observable} from 'rxjs';
import {AuthService} from '../../services/auth-service';import {Sale} from '../../services/pos-api';import {BillingApi,BillingContext,FiscalClient,FiscalConcept,FiscalData,FiscalDetail,FiscalInvoice,FiscalSale,SatEntry} from '../../services/billing-api';
@Component({imports:[DatePipe,JsonPipe,FormsModule,MatButtonModule,MatCardModule,MatFormFieldModule,MatInputModule],templateUrl:'./billing.html',styleUrl:'../sales/sales.scss',changeDetection:ChangeDetectionStrategy.OnPush})
export class BillingPage{
 private readonly api=inject(BillingApi);private readonly auth=inject(AuthService);private readonly destroy=inject(DestroyRef);private readonly changes=inject(ChangeDetectorRef);
 context?:BillingContext;detail?:FiscalDetail;clients:FiscalClient[]=[];invoices:FiscalInvoice[]=[];sales:Sale[]=[];owners:{id:string;name:string}[]=[];catalogRows:SatEntry[]=[];
 busy=false;error='';notice='';clientQuery='';clientPage=0;moreClients=false;invoiceState='';invoicePage=0;moreInvoices=false;saleQuery='';salePage=0;moreSales=false;
 ownerQuery='';clientId:string|null=null;clientEditing=false;
 client={ownerId:'',fiscal:this.blankFiscal(),usage:'',email:'',active:true,expectedVersion:0,reason:''};
 issuer=this.blankFiscal();issuerVersion=0;issuerReason='';
 selectedSale?:FiscalSale;concepts:FiscalConcept[]=[];selectedClient='';paymentForm='';reviewed=false;draftReason='';
 catalogName='c_ClaveProdServ';catalogQuery='';commandReason='';motive='';replacementUuid='';
 draftKey=this.uuid();commandKey=this.uuid();cancelKey=this.uuid();
 readonly decimalPattern=DecimalPatterns.quantity;readonly uuidPattern='[0-9A-Fa-f]{8}(-[0-9A-Fa-f]{4}){3}-[0-9A-Fa-f]{12}';
 readonly states=['DRAFT','QUEUED','PROCESSING','TEST_VALIDATED','TEST_CANCELLED','STAMPED','CANCEL_PENDING','CANCELLED','UNKNOWN','REJECTED','VOID'];
 readonly labels:Record<string,string>={DRAFT:'Borrador',QUEUED:'Solicitud en cola',PROCESSING:'Procesando',TEST_VALIDATED:'Prueba validada · NO timbrado',TEST_CANCELLED:'Cancelación de prueba · SIN efectos fiscales',STAMPED:'Timbrado por PAC',CANCEL_PENDING:'Cancelación pendiente de confirmación',CANCELLED:'Cancelación confirmada',UNKNOWN:'Resultado incierto · consultar proveedor',REJECTED:'Rechazado',VOID:'Borrador archivado localmente'};
 constructor(){this.loadContext();this.loadClients();this.loadInvoices();this.loadSales();}
 uuid(){return crypto.randomUUID();}can(p:string){return this.auth.user()?.permissions.includes(p)??false;}
 private blankFiscal():FiscalData{return {rfc:'',name:'',postalCode:'',regime:''};}
 clientUsages(){const individual=this.client.fiscal.rfc.length===13;return this.context?.catalogs.c_UsoCFDI.filter(u=>u.regimes?.includes(this.client.fiscal.regime)&&(individual?u.individual:u.company))??[];}
 editClient(c:FiscalClient|null){this.clientEditing=true;this.clientId=c?.id??null;this.client=c?{ownerId:c.ownerId,fiscal:{...c.fiscal},usage:c.usage,email:c.email??'',active:c.active,expectedVersion:c.version,reason:''}:{ownerId:'',fiscal:this.blankFiscal(),usage:'',email:'',active:true,expectedVersion:0,reason:''};}
 findOwners(){this.api.owners(this.ownerQuery).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:v=>{this.owners=v;this.changes.markForCheck();},error:e=>this.fail(e)});}
 saveClient(f:NgForm){if(f.invalid)return;this.run(this.api.client(this.clientId,this.client),()=>{this.clientEditing=false;this.loadClients();this.notice='Perfil fiscal guardado; no sustituye validación del RFC ante SAT.';});}
 saveIssuer(f:NgForm){if(f.invalid)return;this.run(this.api.issuer(this.issuer,this.issuerVersion,this.issuerReason),i=>{this.issuerVersion=i.version;this.issuerReason='';this.loadContext();this.notice='Emisor guardado. No se cargaron certificados ni secretos.';});}
 prepare(id:string){this.run(this.api.sale(id),sale=>{this.selectedSale=sale;this.selectedClient='';this.paymentForm='';this.reviewed=false;this.draftReason='';this.draftKey=this.uuid();this.concepts=sale.items.map(i=>({saleItemId:i.id,productServiceKey:'',unitKey:'',taxObject:'',unitValue:'',discount:'0',taxes:[]}));});}
 addTax(index:number){this.concepts[index].taxes.push({direction:'TRANSFER',tax:'',factor:'TASA',rate:null});this.draftKey=this.uuid();this.reviewed=false;}
 removeTax(index:number,tax:number){this.concepts[index].taxes.splice(tax,1);this.changed();}
 changed(){this.draftKey=this.uuid();this.reviewed=false;}
 saveDraft(f:NgForm){if(f.invalid||!this.selectedSale||!this.reviewed)return;
  const concepts=this.concepts.map(c=>({...c,taxes:c.taxes.map(t=>({...t,rate:t.factor==='EXENTO'?null:t.rate}))}));
  this.run(this.api.create(this.draftKey,this.selectedSale.id,this.selectedClient,this.paymentForm,this.reviewed,this.draftReason,concepts),d=>{this.selectedSale=undefined;this.show(d);this.loadInvoices();this.notice='Borrador fiscal inmutable preparado. Todavía no se envió al proveedor.';});
 }
 searchCatalog(){this.api.catalog(this.catalogName,this.catalogQuery).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:r=>{this.catalogRows=r;this.changes.markForCheck();},error:e=>this.fail(e)});}
 open(id:string){this.run(this.api.get(id),d=>this.show(d));}
 reload(){if(this.detail)this.open(this.detail.invoice.id);this.loadInvoices();}
 private show(d:FiscalDetail){this.detail=d;this.commandReason='';this.motive='';this.replacementUuid='';this.commandKey=this.uuid();this.cancelKey=this.uuid();}
 hasActive(){return this.detail?.operations.some(o=>o.state==='QUEUED'||o.state==='RUNNING')??false;}
 command(action:'stamp'|'status'|'void',f:NgForm){if(!this.detail||f.invalid)return;this.run(this.api.command(this.detail.invoice.id,action,this.commandKey,this.detail.invoice.version,this.commandReason),d=>{this.show(d);this.loadInvoices();this.notice=action==='void'?'Archivado local, sin cancelación fiscal.':'Solicitud registrada. Actualiza para ver la respuesta del trabajador.';});}
 cancel(f:NgForm){if(!this.detail||f.invalid)return;this.run(this.api.cancel(this.detail.invoice.id,this.cancelKey,this.detail.invoice.version,this.motive,this.motive==='01'?this.replacementUuid:null,this.commandReason),d=>{this.show(d);this.loadInvoices();this.notice='Solicitud registrada; no se considera cancelado hasta recibir confirmación.';});}
 download(id:string,type:string){if(!this.detail)return;const invoice=this.detail.invoice;this.run(this.api.document(invoice.id,id),blob=>{const url=URL.createObjectURL(blob),a=document.createElement('a');a.href=url;a.download=(invoice.environment==='TEST'?'PRUEBA-SIN-VALIDEZ-FISCAL-':'CFDI-')+invoice.id+'-'+id+'.'+(type==='PDF'?'pdf':type==='XML'?'xml':'txt');a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);});}
 filterClients(){this.clientPage=0;this.loadClients();}clientsBy(d:number){this.clientPage+=d;this.loadClients();}
 filterInvoices(){this.invoicePage=0;this.loadInvoices();}invoicesBy(d:number){this.invoicePage+=d;this.loadInvoices();}
 filterSales(){this.salePage=0;this.loadSales();}salesBy(d:number){this.salePage+=d;this.loadSales();}
 private loadContext(){this.api.context().pipe(takeUntilDestroyed(this.destroy)).subscribe({next:c=>{this.context=c;if(c.issuer){this.issuer={...c.issuer.fiscal};this.issuerVersion=c.issuer.version;}this.changes.markForCheck();},error:e=>this.fail(e)});}
 private loadClients(){const q=this.clientQuery,page=this.clientPage;this.api.clients(q,page).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:c=>{if(q===this.clientQuery&&page===this.clientPage){this.clients=c.slice(0,20);this.moreClients=c.length>20;}this.changes.markForCheck();},error:e=>this.fail(e)});}
 private loadInvoices(){const state=this.invoiceState,page=this.invoicePage;this.api.invoices(state,page).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:c=>{if(state===this.invoiceState&&page===this.invoicePage){this.invoices=c.slice(0,20);this.moreInvoices=c.length>20;}this.changes.markForCheck();},error:e=>this.fail(e)});}
 private loadSales(){const q=this.saleQuery,page=this.salePage;this.api.sales(q,page).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:c=>{if(q===this.saleQuery&&page===this.salePage){this.sales=c.slice(0,20);this.moreSales=c.length>20;}this.changes.markForCheck();},error:e=>this.fail(e)});}
 private fail(e:Error){this.error=e.message;this.changes.markForCheck();}
 private run<T>(r:Observable<T>,done:(v:T)=>void){if(this.busy)return;this.busy=true;this.error='';this.notice='';r.pipe(takeUntilDestroyed(this.destroy),finalize(()=>{this.busy=false;this.changes.markForCheck();})).subscribe({next:done,error:e=>this.fail(e)});}
}
