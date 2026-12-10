import {HttpClient} from '@angular/common/http';import {inject,Injectable} from '@angular/core';import {API_BASE_URL} from '../core/api-base-url';
export interface PaymentMethod{id:string;code:string;name:string;cash:boolean;active:boolean;version:number;}
export interface CashRegister{id:string;name:string;active:boolean;version:number;}
export interface CashSession{id:string;registerId:string;register:string;cashierId:string;cashier:string;currency:string;state:string;opening:string;counted:string|null;expectedAtClose:string|null;difference:string|null;closeReason:string|null;version:number;openedAt:string;closedAt:string|null;}
export interface CashMovement{id:string;type:string;method:string;cash:boolean;amount:string;reason:string;paymentId:string|null;refundPaymentId:string|null;actor:string;recordedAt:string;}
export interface Cut{session:CashSession;expectedCash:string;methods:{method:string;cash:boolean;sales:string;refunds:string;net:string}[];movements:CashMovement[];}
export interface CashContext{registers:CashRegister[];methods:PaymentMethod[];current:CashSession|null;currency:string;}
export interface ProductOption{id:string;sku:string;name:string;unit:string;requiresPrescription:boolean;price:string|null;version:number;}
export interface ServiceOption{id:string;code:string;name:string;price:string;active:boolean;version:number;}
export interface SaleContext{products:ProductOption[];services:ServiceOption[];methods:PaymentMethod[];current:CashSession|null;currency:string;}
export interface Sale{id:string;state:string;ownerId:string|null;petId:string|null;customer:string;patient:string|null;currency:string;total:string;version:number;createdBy:string;createdAt:string;confirmedAt:string|null;}
export interface SaleItem{id:string;kind:'PRODUCT'|'SERVICE';productId:string|null;serviceId:string|null;name:string;unit:string;quantity:string;price:string;gross:string;discount:string;total:string;discountReason:string|null;prescriptionReference:string|null;prescriptionChecked:boolean;}
export interface Payment{id:string;saleId:string;sessionId:string;methodId:string;method:string;cash:boolean;amount:string;tendered:string|null;change:string|null;reference:string|null;actor:string;recordedAt:string;}
export interface Allocation{id:string;itemId:string;productId:string;batchId:string;product:string;batch:string;expiresAt:string|null;quantity:string;movementId:string;}
export interface SaleDetail{sale:Sale;items:SaleItem[];payments:Payment[];allocations:Allocation[];refund:{id:string;sessionId:string;reason:string;actor:string;recordedAt:string}|null;returns:{allocationId:string;received:string;restocked:string;movementId:string|null}[];events:{id:string;type:string;detail:unknown;actor:string;recordedAt:string}[];}
export interface CartItem{kind:'PRODUCT'|'SERVICE';catalogId:string;quantity:string;discount:string;discountReason:string;prescriptionReference:string;prescriptionChecked:boolean;}
export interface PaymentInput{methodId:string;amount:string;tendered:string|null;reference:string|null;}
export interface PhysicalReturn{allocationId:string;received:string;restock:string;fit:boolean;}
@Injectable({providedIn:'root'})
export class PosApi{
 private readonly http=inject(HttpClient);private readonly base=inject(API_BASE_URL);
 salesContext(q=''){return this.http.get<SaleContext>(this.base+'/sales/context',{params:{q}});}
 customers(q:string){return this.http.get<{id:string;name:string}[]>(this.base+'/sales/customers',{params:{q}});}
 pets(owner:string){return this.http.get<{id:string;name:string}[]>(this.base+'/sales/customers/'+owner+'/pets');}
 sales(q:string,state:string,page:number){return this.http.get<Sale[]>(this.base+'/sales',{params:{q,state,page}});}
 sale(id:string){return this.http.get<SaleDetail>(this.base+'/sales/'+id);}
 saveSale(id:string|null,input:{operationId:string;expectedVersion:number;ownerId:string|null;petId:string|null;reason:string;items:CartItem[]}){
  return id?this.http.put<SaleDetail>(this.base+'/sales/'+id,input):this.http.post<SaleDetail>(this.base+'/sales',input);
 }
 checkout(id:string,operationId:string,expectedVersion:number,sessionId:string,payments:PaymentInput[]){return this.http.post<SaleDetail>(this.base+'/sales/'+id+'/checkout',{operationId,expectedVersion,sessionId,payments});}
 cancel(id:string,operationId:string,expectedVersion:number,reason:string){return this.http.post<SaleDetail>(this.base+'/sales/'+id+'/cancel',{operationId,expectedVersion,reason});}
 refund(id:string,operationId:string,expectedVersion:number,sessionId:string,reason:string,returns:PhysicalReturn[]){return this.http.post<SaleDetail>(this.base+'/sales/'+id+'/refund',{operationId,expectedVersion,sessionId,reason,returns});}
 price(id:string,price:string,expectedVersion:number,reason:string){return this.http.put<ProductOption>(this.base+'/sales/products/'+id+'/price',{price,expectedVersion,reason});}
 service(id:string|null,input:{code:string;name:string;price:string;active:boolean;expectedVersion:number;reason:string}){return id?this.http.put<ServiceOption>(this.base+'/sales/services/'+id,input):this.http.post<ServiceOption>(this.base+'/sales/services',input);}
 cashContext(){return this.http.get<CashContext>(this.base+'/cash/context');}
 sessions(page:number){return this.http.get<CashSession[]>(this.base+'/cash/sessions',{params:{page}});}
 cut(id:string){return this.http.get<Cut>(this.base+'/cash/sessions/'+id);}
 open(operationId:string,registerId:string,opening:string){return this.http.post<Cut>(this.base+'/cash/sessions',{operationId,registerId,opening});}
 close(id:string,operationId:string,expectedVersion:number,counted:string,reason:string){return this.http.post<Cut>(this.base+'/cash/sessions/'+id+'/close',{operationId,expectedVersion,counted,reason});}
 cashMovement(id:string,operationId:string,expectedVersion:number,direction:string,amount:string,reason:string){return this.http.post<Cut>(this.base+'/cash/sessions/'+id+'/movements',{operationId,expectedVersion,direction,amount,reason});}
 register(id:string|null,input:{name:string;active:boolean;expectedVersion:number;reason:string}){return id?this.http.put<CashRegister>(this.base+'/cash/registers/'+id,input):this.http.post<CashRegister>(this.base+'/cash/registers',input);}
 method(id:string,input:{name:string;active:boolean;expectedVersion:number;reason:string}){return this.http.put<PaymentMethod>(this.base+'/cash/methods/'+id,input);}
}
