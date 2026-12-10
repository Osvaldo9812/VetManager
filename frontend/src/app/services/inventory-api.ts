import {HttpClient} from '@angular/common/http';
import {inject,Injectable} from '@angular/core';
import {API_BASE_URL} from '../core/api-base-url';

export type ProductState='ACTIVE'|'INACTIVE'|'ALL';
export type OutPurpose='SALE'|'CONSUMPTION'|'DISPOSAL';
export interface Product{
  medication?:boolean|null;id:string;sku:string;name:string;unit:string;minimum:string;lotControlled:boolean;requiresPrescription:boolean;
  active:boolean;categoryId:string|null;presentationId:string|null;version:number;total:string;available:string;
}
export interface ProductBatch{id:string;productId:string;code:string;expiresAt:string|null;origin:string;quantity:string;version:number;}
export interface Movement{
  id:string;operationId:string;productId:string;batchId:string;batch:string;type:string;product:string;sku:string;unit:string;
  delta:string;before:string;after:string;reason:string;supplier:string|null;applicationId:string|null;actor:string;recordedAt:string;
}
export interface Supplier{id:string;name:string;phone:string|null;email:string|null;address:string|null;active:boolean;version:number;}
export interface InventoryContext{
  categories:{id:string;name:string}[];
  presentations:{id:string;name:string;unit:string;unitsPerPackage:string}[];
  suppliers:Supplier[];today:string;zone:string;
}
export interface InventoryDetail{
  product:Product;batches:ProductBatch[];movements:Movement[];
  changes:{id:string;reason:string;actor:string;recordedAt:string;before:Product|null;after:Product}[];
}
export interface StockAlert{type:string;productId:string;product:string;batchId:string|null;batch:string|null;expiresAt:string|null;quantity:string;unit:string;}
export interface Allocation{batchId:string;batch:string;expiresAt:string|null;quantity:string;}
export interface ProductInput{medication?:boolean|null;
  sku:string;name:string;unit:string;minimum:string;lotControlled:boolean;requiresPrescription:boolean;active:boolean;
  categoryId:string|null;presentationId:string|null;version:number;reason:string;
}
export interface SupplierInput{name:string;phone:string;email:string;address:string;active:boolean;version:number;reason:string;}

@Injectable({providedIn:'root'})
export class InventoryApi{
  private readonly http=inject(HttpClient);
  private readonly base=inject(API_BASE_URL)+'/inventory';
  context(){return this.http.get<InventoryContext>(this.base+'/context');}
  products(q:string,state:ProductState,page:number){return this.http.get<Product[]>(this.base+'/products',{params:{q,state,page}});}
  get(id:string){return this.http.get<InventoryDetail>(this.base+'/products/'+id);}
  save(input:ProductInput,id:string|null){return id?this.http.put<Product>(this.base+'/products/'+id,input):this.http.post<Product>(this.base+'/products',input);}
  category(name:string){return this.http.post<void>(this.base+'/categories',{name});}
  presentation(name:string,unit:string,unitsPerPackage:string){return this.http.post<void>(this.base+'/presentations',{name,unit,unitsPerPackage});}
  supplier(input:SupplierInput,id:string|null){return id?this.http.put<Supplier>(this.base+'/suppliers/'+id,input):this.http.post<Supplier>(this.base+'/suppliers',input);}
  batch(productId:string,code:string,expiresAt:string){return this.http.post<ProductBatch>(this.base+'/batches',{productId,code,expiresAt});}
  entry(operationId:string,productId:string,batchId:string|null,supplierId:string|null,quantity:string,reason:string){
    return this.http.post<Movement[]>(this.base+'/entries',{operationId,productId,batchId,supplierId,quantity,reason});
  }
  out(operationId:string,productId:string,batchId:string|null,purpose:OutPurpose,quantity:string,reason:string){
    return this.http.post<Movement[]>(this.base+'/out',{operationId,productId,batchId,purpose,quantity,reason});
  }
  adjust(operationId:string,productId:string,batchId:string,counted:string,expectedVersion:number,reason:string){
    return this.http.post<Movement[]>(this.base+'/adjustments',{operationId,productId,batchId,counted,expectedVersion,reason});
  }
  fefo(id:string,quantity:string){return this.http.get<Allocation[]>(this.base+'/products/'+id+'/fefo',{params:{quantity}});}
  alerts(days:number){return this.http.get<StockAlert[]>(this.base+'/alerts',{params:{days}});}
  movements(page:number,productId?:string,batchId?:string){
    return this.http.get<Movement[]>(this.base+'/movements',{params:{page,...(productId&&{productId}),...(batchId&&{batchId})}});
  }
  export(q:string,state:ProductState){return this.http.get(this.base+'/reports/stock.csv',{params:{q,state},responseType:'blob'});}
}
