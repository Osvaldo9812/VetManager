import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { API_BASE_URL } from '../core/api-base-url';

export interface Clinic { name:string; address:string; contact:string; }
export interface PrescriptionSchedule { frequency:string; duration:string; startsOn:string|null; endsOn:string|null; }
export interface PrescriptionItem {
  medicine:string; dose:string|null; unit:string; route:string;
  schedule:PrescriptionSchedule; instructions:string;
}
export interface PrescriptionContent { treatment:{instructions:string}; items:PrescriptionItem[]; }
export interface Prescription {
  id:string; consultationId:string; version:number; issuedAt:string; correctionReason:string|null;
  snapshot:{clinic:Clinic; veterinarian:{name:string; registration:string};petId:string;patient:string;
    patientCode:string;species:string;owner:string|null;zone:string};
  treatment:{instructions:string};items:PrescriptionItem[];
}
export interface PrescriptionSummary {
  id:string;consultationId:string;patient:string;veterinarian:string;version:number;issuedAt:string;
}
export interface PrescriptionContext {
  settings:{clinic:Clinic|null;version:number};
  profile:{name:string;registration:string|null}|null;
  consultations:{id:string;pet:string;veterinarian:string}[];
}

@Injectable({providedIn:'root'})
export class PrescriptionApi {
  private readonly http=inject(HttpClient);
  private readonly base=inject(API_BASE_URL)+'/prescriptions';
  context() { return this.http.get<PrescriptionContext>(this.base+'/context'); }
  history(page:number,pet?:string) {
    return this.http.get<PrescriptionSummary[]>(this.base,{params:{page,...(pet && {pet})}});
  }
  get(id:string,version?:number) {
    return this.http.get<Prescription>(this.base+'/'+id,{params:version?{version}:{}});
  }
  issue(consultationId:string,content:PrescriptionContent) {
    return this.http.post<Prescription>(this.base,{consultationId,content});
  }
  correct(id:string,expectedVersion:number,reason:string,content:PrescriptionContent) {
    return this.http.post<Prescription>(this.base+'/'+id+'/corrections',{expectedVersion,reason,content});
  }
  pdf(id:string,version:number) {
    return this.http.get(this.base+'/'+id+'/pdf',{params:{version},responseType:'blob'});
  }
  settings(clinic:Clinic,version:number) {
    return this.http.put<{clinic:Clinic;version:number}>(this.base+'/settings',{clinic,version});
  }
  profile(registration:string) {
    return this.http.put<{name:string;registration:string}>(this.base+'/profile',{registration});
  }
}
