import { HttpClient } from '@angular/common/http';
import { Injectable,inject } from '@angular/core';
import { API_BASE_URL } from '../core/api-base-url';

export interface Kennel { id:string;code:string;description:string;active:boolean;occupied:boolean; }
export interface HospitalizationSummary {
  id:string;consultationId:string;petId:string;patient:string;veterinarian:string;reason:string;
  admittedAt:string;dischargedAt:string|null;kennelId:string|null;kennel:string|null;
}
export interface HospitalizationContext {
  kennels:Kennel[];consultations:{id:string;patient:string;veterinarian:string}[];zone:string;today:string;
}
export interface MonitoringInput {
  occurredAt:string;weight:number|null;temperature:number|null;heartRate:number|null;respiratoryRate:number|null;notes:string;
}
export interface Monitoring extends MonitoringInput {id:string;recordedAt:string;actor:string;}
export interface FeedingInput {
  occurredAt:string;food:string;amount:string|null;unit:string;tolerance:string;notes:string;
}
export interface Feeding extends FeedingInput {id:string;recordedAt:string;actor:string;}
export interface MedicationInput {occurredAt:string;prescriptionItemId:string;dose:string|null;notes:string;}
export interface Medication extends MedicationInput {
  id:string;recordedAt:string;actor:string;medicine:string;unit:string;route:string;
}
export interface HospitalizationOrder {
  id:string;medicine:string;dose:string;unit:string;route:string;frequency:string;duration:string;version:number;
}
export interface DischargeInput {condition:string;summary:string;instructions:string;followUpDate:string|null;}
export interface Discharge extends DischargeInput {dischargedAt:string;veterinarian:string;actor:string;}
export interface Hospitalization {
  patient:HospitalizationSummary;canManage:boolean;canCare:boolean;
  stays:{id:string;kennelId:string;kennel:string;startedAt:string;endedAt:string|null;actor:string}[];
  monitoring:Monitoring[];feeding:Feeding[];medication:Medication[];orders:HospitalizationOrder[];discharge:Discharge|null;
}
export type HospitalizationState='ACTIVE'|'DISCHARGED'|'ALL';

@Injectable({providedIn:'root'})
export class HospitalizationApi {
  private readonly http=inject(HttpClient);
  private readonly base=inject(API_BASE_URL)+'/hospitalizations';
  context(){return this.http.get<HospitalizationContext>(this.base+'/context');}
  history(page:number,state:HospitalizationState,pet?:string){
    return this.http.get<HospitalizationSummary[]>(this.base,{params:{page,state,...(pet&&{pet})}});
  }
  get(id:string){return this.http.get<Hospitalization>(this.base+'/'+id);}
  admit(consultationId:string,kennelId:string,reason:string){
    return this.http.post<Hospitalization>(this.base,{consultationId,kennelId,reason});
  }
  transfer(id:string,kennelId:string){return this.http.put<Hospitalization>(this.base+'/'+id+'/kennel',{kennelId});}
  monitor(id:string,input:MonitoringInput){return this.http.post<Hospitalization>(this.base+'/'+id+'/monitoring',input);}
  feed(id:string,input:FeedingInput){return this.http.post<Hospitalization>(this.base+'/'+id+'/feeding',input);}
  medicate(id:string,input:MedicationInput){return this.http.post<Hospitalization>(this.base+'/'+id+'/medication',input);}
  discharge(id:string,input:DischargeInput){return this.http.post<Hospitalization>(this.base+'/'+id+'/discharge',input);}
  addKennel(code:string,description:string){return this.http.post<void>(this.base+'/kennels',{code,description});}
  kennelStatus(id:string,active:boolean){return this.http.put<void>(this.base+'/kennels/'+id+'/status',{active});}
}
