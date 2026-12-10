import {HttpClient} from '@angular/common/http';
import {inject,Injectable} from '@angular/core';
import {API_BASE_URL} from '../core/api-base-url';

export type SurgeryState='SCHEDULED'|'IN_PROGRESS'|'COMPLETED'|'CANCELLED';
export interface SurgerySchedule {startsAt:string;endsAt:string;}
export interface SurgerySummary {
  id:string;consultationId:string;petId:string;patient:string;veterinarian:string;procedure:string;
  schedule:SurgerySchedule;state:SurgeryState;startedAt:string|null;endedAt:string|null;version:number;patientActive:boolean;
}
export interface SurgeryContext {
  consultations:{id:string;patient:string;veterinarian:string}[];staff:{id:string;name:string}[];zone:string;today:string;
}
export interface SurgeryEventData {
  procedure?:string;assessment?:string;cleared?:boolean;protocol?:string;monitoring?:string;findings?:string;
  complications?:string;outcome?:string;evolution?:string;plan?:string;reason?:string;correctionReason?:string;
  from?:SurgeryState;to?:SurgeryState;role?:string;userId?:string;memberId?:string;name?:string;category?:string;
  before?:SurgerySchedule;after?:SurgerySchedule;schedule?:SurgerySchedule;
}
export interface SurgeryEvent {id:string;type:string;occurredAt:string;recordedAt:string;actor:string;data:SurgeryEventData;}
export interface SurgicalTeamMember {
  id:string;userId:string;name:string;role:string;assignedBy:string;assignedAt:string;revokedBy:string|null;revokedAt:string|null;
}
export interface SurgeryDocument {id:string;name:string;type:string;size:number;actor:string;recordedAt:string;}
export interface ConsentDocument {id:string;name:string;size:number;signedBy:string;signedAt:string;actor:string;recordedAt:string;}
export interface SurgicalProcedure {
  surgery:SurgerySummary;canManage:boolean;canDocument:boolean;canCare:boolean;canAttach:boolean;
  team:SurgicalTeamMember[];events:SurgeryEvent[];attachments:SurgeryDocument[];consents:ConsentDocument[];
}
export interface PreoperativeInput {occurredAt:string;assessment:string;cleared:boolean;reason:string;}
export interface AnesthesiaInput {occurredAt:string;protocol:string;monitoring:string;}
export interface ReportInput {occurredAt:string;procedure:string;findings:string;complications:string;outcome:string;correctionReason:string;}
export interface PostoperativeInput {occurredAt:string;evolution:string;plan:string;}

@Injectable({providedIn:'root'})
export class SurgeryApi {
  private readonly http=inject(HttpClient);
  private readonly base=inject(API_BASE_URL)+'/surgeries';
  context(){return this.http.get<SurgeryContext>(this.base+'/context');}
  history(page:number,state:SurgeryState|'',pet?:string){
    return this.http.get<SurgerySummary[]>(this.base,{params:{page,...(state&&{state}),...(pet&&{pet})}});
  }
  get(id:string){return this.http.get<SurgicalProcedure>(this.base+'/'+id);}
  plan(consultationId:string,procedure:string,startsAt:string,duration:number){
    return this.http.post<SurgicalProcedure>(this.base,{consultationId,procedure,startsAt,duration});
  }
  reschedule(id:string,version:number,startsAt:string,duration:number,reason:string){
    return this.http.put<SurgicalProcedure>(this.base+'/'+id+'/schedule',{version,startsAt,duration,reason});
  }
  state(id:string,version:number,state:SurgeryState,reason:string){
    return this.http.put<SurgicalProcedure>(this.base+'/'+id+'/status',{version,state,reason});
  }
  assign(id:string,version:number,userId:string,role:string){
    return this.http.post<SurgicalProcedure>(this.base+'/'+id+'/team',{version,userId,role});
  }
  revoke(id:string,version:number,member:string,reason:string){
    return this.http.put<SurgicalProcedure>(this.base+'/'+id+'/team/'+member+'/revoke',{version,reason});
  }
  preoperative(id:string,input:PreoperativeInput){return this.http.post<SurgicalProcedure>(this.base+'/'+id+'/preoperative',input);}
  anesthesia(id:string,input:AnesthesiaInput){return this.http.post<SurgicalProcedure>(this.base+'/'+id+'/anesthesia',input);}
  report(id:string,input:ReportInput){return this.http.post<SurgicalProcedure>(this.base+'/'+id+'/reports',input);}
  postoperative(id:string,input:PostoperativeInput){return this.http.post<SurgicalProcedure>(this.base+'/'+id+'/postoperative',input);}
  upload(id:string,file:File,category:string,signedBy:string,signedAt:string){
    const form=new FormData();
    form.append('file',file);form.append('category',category);
    if(category==='CONSENT'){form.append('signedBy',signedBy);form.append('signedAt',signedAt);}
    return this.http.post<SurgicalProcedure>(this.base+'/'+id+'/documents',form);
  }
  download(id:string,document:string){return this.http.get(this.base+'/'+id+'/documents/'+document,{responseType:'blob'});}
}
