import {HttpClient} from '@angular/common/http';
import {inject,Injectable} from '@angular/core';
import {API_BASE_URL} from '../core/api-base-url';
import {Supplier,SupplierInput} from './inventory-api';
export type PurchaseState='DRAFT'|'SUBMITTED'|'PARTIALLY_RECEIVED'|'RECEIVED'|'CANCELLED';
export interface PurchaseOrder{id:string;supplierId:string;supplier:string;currency:string;state:PurchaseState;notes:string;version:number;createdBy:string;createdAt:string;updatedAt:string;}
export interface PurchaseLine{id:string;productId:string;product:string;sku:string;unit:string;lotControlled:boolean;quantity:string;unitCost:string;received:string;}
export interface ReceivedLine{id:string;receiptId:string;orderLineId:string;productId:string;product:string;batchId:string;batch:string;expiresAt:string|null;quantity:string;unitCost:string;returned:string;movementId:string;reason:string;actor:string;recordedAt:string;}
export interface ReturnedLine{id:string;receiptLineId:string;product:string;batch:string;quantity:string;unitCost:string;movementId:string;reason:string;actor:string;recordedAt:string;}
export interface PurchaseDetail{order:PurchaseOrder;lines:PurchaseLine[];receipts:ReceivedLine[];returns:ReturnedLine[];events:{id:string;type:string;detail:unknown;actor:string;recordedAt:string}[];orderedCost:string;receivedCost:string;returnedCost:string;}
export interface ProductOption{id:string;sku:string;name:string;unit:string;lotControlled:boolean;}
export interface PurchaseContext{suppliers:Supplier[];products:ProductOption[];today:string;zone:string;}
export interface OrderLineInput{productId:string;quantity:string;unitCost:string;}
export interface DraftInput{operationId:string;supplierId:string;currency:string;notes:string;expectedVersion:number;lines:OrderLineInput[];}
export interface ReceiptInput{orderLineId:string;quantity:string;unitCost:string;batchCode:string|null;expiresAt:string|null;}
export interface ReturnInput{receiptLineId:string;quantity:string;}
@Injectable({providedIn:'root'})
export class PurchaseApi{
 private readonly http=inject(HttpClient);private readonly base=inject(API_BASE_URL)+'/purchases';
 context(q=''){return this.http.get<PurchaseContext>(this.base+'/context',{params:{q}});}
 orders(q:string,state:string,supplierId:string,page:number){return this.http.get<PurchaseOrder[]>(this.base+'/orders',{params:{q,page,...(state&&{state}),...(supplierId&&{supplierId})}});}
 get(id:string){return this.http.get<PurchaseDetail>(this.base+'/orders/'+id);}
 save(id:string|null,input:DraftInput){return id?this.http.put<PurchaseDetail>(this.base+'/orders/'+id,input):this.http.post<PurchaseDetail>(this.base+'/orders',input);}
 transition(id:string,action:'submit'|'cancel',operationId:string,expectedVersion:number,reason:string){return this.http.post<PurchaseDetail>(this.base+'/orders/'+id+'/'+action,{operationId,expectedVersion,reason});}
 receive(id:string,operationId:string,expectedVersion:number,reason:string,lines:ReceiptInput[]){return this.http.post<PurchaseDetail>(this.base+'/orders/'+id+'/receipts',{operationId,expectedVersion,reason,lines});}
 returnGoods(id:string,operationId:string,expectedVersion:number,reason:string,lines:ReturnInput[]){return this.http.post<PurchaseDetail>(this.base+'/orders/'+id+'/returns',{operationId,expectedVersion,reason,lines});}
 suppliers(q:string,state:string,page:number){return this.http.get<Supplier[]>(this.base+'/suppliers',{params:{q,state,page}});}
 supplier(id:string|null,input:SupplierInput){return id?this.http.put<Supplier>(this.base+'/suppliers/'+id,input):this.http.post<Supplier>(this.base+'/suppliers',input);}
 archive(id:string,expectedVersion:number,reason:string){return this.http.delete<Supplier>(this.base+'/suppliers/'+id,{body:{expectedVersion,reason}});}
}
