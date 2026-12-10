import {HttpClient} from '@angular/common/http';import {inject,Injectable} from '@angular/core';import {API_BASE_URL} from '../core/api-base-url';import {Sale,SaleItem} from './pos-api';
export interface FiscalData{rfc:string;name:string;postalCode:string;regime:string;}
export interface FiscalClient{id:string;ownerId:string;fiscal:FiscalData;usage:string;email:string|null;active:boolean;version:number;}
export interface SatEntry{code:string;name:string;from:string;until:string|null;individual?:boolean;company?:boolean;regimes?:string[];}
export interface BillingContext{provider:string;environment:string;enabled:boolean;productionReady:boolean;notice:string;issuer:{fiscal:FiscalData;version:number}|null;catalogs:{release:string;source:string;sha256:string;retrievedOn:string;c_RegimenFiscal:SatEntry[];c_UsoCFDI:SatEntry[];c_FormaPago:SatEntry[];c_ObjetoImp:SatEntry[]};}
export interface FiscalInvoice{id:string;saleId:string;clientId:string;environment:string;provider:string;state:string;requestKey:string;uuid:string|null;providerReference:string|null;version:number;createdAt:string;updatedAt:string;}
export interface FiscalDetail{invoice:FiscalInvoice;snapshot:unknown;operations:{id:string;type:string;state:string;code:string|null;actor:string;createdAt:string;completedAt:string|null}[];documents:{id:string;type:string;sha256:string;createdAt:string}[];events:{id:string;type:string;code:string|null;actor:string;createdAt:string;data:unknown}[];}
export interface TaxInput{direction:'TRANSFER'|'WITHHOLDING';tax:string;factor:'TASA'|'EXENTO';rate:string|null;}
export interface FiscalConcept{saleItemId:string;productServiceKey:string;unitKey:string;taxObject:string;unitValue:string;discount:string;taxes:TaxInput[];}
export interface FiscalSale{id:string;ownerId:string|null;currency:string;total:string;version:number;items:SaleItem[];}
@Injectable({providedIn:'root'})
export class BillingApi{
 private readonly http=inject(HttpClient);private readonly base=inject(API_BASE_URL)+'/billing';
 context(){return this.http.get<BillingContext>(this.base+'/context');}
 owners(q:string){return this.http.get<{id:string;name:string}[]>(this.base+'/owners',{params:{q}});}
 clients(q:string,page:number){return this.http.get<FiscalClient[]>(this.base+'/clients',{params:{q,page}});}
 client(id:string|null,input:{ownerId:string;fiscal:FiscalData;usage:string;email:string;active:boolean;expectedVersion:number;reason:string}){return id?this.http.put<FiscalClient>(this.base+'/clients/'+id,input):this.http.post<FiscalClient>(this.base+'/clients',input);}
 issuer(fiscal:FiscalData,expectedVersion:number,reason:string){return this.http.put<{fiscal:FiscalData;version:number}>(this.base+'/issuer',{fiscal,expectedVersion,reason});}
 sales(q:string,page:number){return this.http.get<Sale[]>(this.base+'/sales',{params:{q,page}});}
 sale(id:string){return this.http.get<FiscalSale>(this.base+'/sales/'+id);}
 catalog(name:string,q:string){return this.http.get<SatEntry[]>(this.base+'/catalogs/'+name,{params:{q}});}
 create(operationId:string,saleId:string,clientId:string,paymentForm:string,reviewed:boolean,reason:string,concepts:FiscalConcept[]){return this.http.post<FiscalDetail>(this.base+'/invoices',{operationId,saleId,clientId,paymentForm,reviewed,reason,concepts});}
 invoices(state:string,page:number){return this.http.get<FiscalInvoice[]>(this.base+'/invoices',{params:{state,page}});}
 get(id:string){return this.http.get<FiscalDetail>(this.base+'/invoices/'+id);}
 command(id:string,action:'stamp'|'status'|'void',operationId:string,expectedVersion:number,reason:string){return this.http.post<FiscalDetail>(this.base+'/invoices/'+id+'/'+action,{operationId,expectedVersion,reason});}
 cancel(id:string,operationId:string,expectedVersion:number,motive:string,replacementUuid:string|null,reason:string){return this.http.post<FiscalDetail>(this.base+'/invoices/'+id+'/cancel',{operationId,expectedVersion,motive,replacementUuid,reason});}
 document(invoice:string,id:string){return this.http.get(this.base+'/invoices/'+invoice+'/documents/'+id,{responseType:'blob'});}
}
