import {HttpClient} from '@angular/common/http';
import {inject,Injectable} from '@angular/core';
import {API_BASE_URL} from '../core/api-base-url';

export type LabState='REQUESTED'|'COLLECTED'|'PROCESSING'|'COMPLETED'|'CANCELLED';
export type ReviewDecision='ACCEPTED'|'REQUIRES_CORRECTION';
export type CatalogKind='LABORATORY'|'METHOD'|'SAMPLE_TYPE';
export interface LabOption{id:string;name:string;}
export interface LabStudy{id:string;code:string;name:string;sampleTypeId:string;}
export interface LabTest{id:string;studyId:string;code:string;name:string;}
export interface LabReference{
  id:string;testId:string;speciesId:string;methodId:string;laboratoryId:string;version:number;
  unit:string;lower:string|null;upper:string|null;text:string|null;
}
export interface ReferenceInput{
  testId:string;speciesId:string;methodId:string;laboratoryId:string;expectedVersion:number;unit:string;
  lower:string|null;upper:string|null;text:string|null;
}
export interface LabContext{
  studies:LabStudy[];tests:LabTest[];laboratories:LabOption[];methods:LabOption[];sampleTypes:LabOption[];
  species:LabOption[];references:LabReference[];staff:LabOption[];consultations:LabOption[];
}
export interface LabSummary{
  id:string;consultationId:string;petId:string;patient:string;studyId:string;methodId:string;laboratoryId:string;
  study:string;method:string;laboratory:string;assignedTo:string;reason:string;state:LabState;
  version:number;requestedAt:string;speciesId:string;sampleTypeId:string;patientActive:boolean;
}
export interface LabReview{decision:ReviewDecision;comment:string;veterinarian:string;reviewedAt:string;}
export interface LabValue{testId:string;test:string;value:string;unit:string;reference:LabReference|null;}
export interface LabResult{
  id:string;version:number;observedAt:string;notes:string|null;correctionReason:string|null;actor:string;recordedAt:string;
  values:LabValue[];review:LabReview|null;
}
export interface LabDocument{id:string;name:string;size:number;actor:string;recordedAt:string;}
export interface LabDetail{
  order:LabSummary;canProcess:boolean;canCancel:boolean;canReview:boolean;canAttach:boolean;tests:LabTest[];
  samples:{id:string;code:string;type:string;collectedAt:string;notes:string|null;actor:string;recordedAt:string}[];
  results:LabResult[];documents:LabDocument[];events:{id:string;type:string;detail:string;actor:string;recordedAt:string}[];
}
export interface ValueInput{testId:string;value:string;unit:string;}
export interface ResultInput{expectedVersion:number;observedAt:string;values:ValueInput[];notes:string;correctionReason:string;}

@Injectable({providedIn:'root'})
export class LaboratoryApi{
  private readonly http=inject(HttpClient);
  private readonly base=inject(API_BASE_URL)+'/laboratory';
  context(){return this.http.get<LabContext>(this.base+'/context');}
  name(kind:CatalogKind,name:string){return this.http.post<void>(this.base+'/catalog/names/'+kind,{name});}
  study(code:string,name:string,sampleTypeId:string){return this.http.post<void>(this.base+'/catalog/studies',{code,name,sampleTypeId});}
  test(studyId:string,code:string,name:string){return this.http.post<void>(this.base+'/catalog/tests',{studyId,code,name});}
  reference(input:ReferenceInput){return this.http.post<void>(this.base+'/catalog/references',input);}
  history(page:number,state:LabState|'',pet?:string){
    return this.http.get<LabSummary[]>(this.base+'/orders',{params:{page,...(state&&{state}),...(pet&&{pet})}});
  }
  request(consultationId:string,studyId:string,methodId:string,laboratoryId:string,assignedTo:string|null,reason:string){
    return this.http.post<LabDetail>(this.base+'/orders',{consultationId,studyId,methodId,laboratoryId,assignedTo,reason});
  }
  get(id:string){return this.http.get<LabDetail>(this.base+'/orders/'+id);}
  state(id:string,version:number,state:LabState,reason:string){return this.http.put<LabDetail>(this.base+'/orders/'+id+'/status',{version,state,reason});}
  sample(id:string,code:string,sampleTypeId:string,collectedAt:string,notes:string){
    return this.http.post<LabDetail>(this.base+'/orders/'+id+'/samples',{code,sampleTypeId,collectedAt,notes});
  }
  result(id:string,input:ResultInput){return this.http.post<LabDetail>(this.base+'/orders/'+id+'/results',input);}
  review(id:string,resultVersion:number,decision:ReviewDecision,comment:string){
    return this.http.post<LabDetail>(this.base+'/orders/'+id+'/reviews',{resultVersion,decision,comment});
  }
  upload(id:string,file:File){const form=new FormData();form.append('file',file);return this.http.post<LabDetail>(this.base+'/orders/'+id+'/documents',form);}
  download(id:string,document:string){return this.http.get(this.base+'/orders/'+id+'/documents/'+document,{responseType:'blob'});}
}
