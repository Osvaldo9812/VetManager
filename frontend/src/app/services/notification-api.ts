import {HttpClient} from '@angular/common/http';import {inject,Injectable} from '@angular/core';import {API_BASE_URL} from '../core/api-base-url';
export type NotificationKind='APPOINTMENT'|'VACCINE'|'DEWORMING'|'FOLLOW_UP'|'HOSPITALIZATION'|'LOW_STOCK'|'EXPIRY';
export type NotificationChannel='INTERNAL'|'EMAIL'|'WHATSAPP';
export interface NotificationRule{type:NotificationKind;channel:NotificationChannel;enabled:boolean;leadMinutes:number;subject:string;body:string;version:number;}
export interface NotificationContext{types:NotificationKind[];channels:NotificationChannel[];rules:NotificationRule[];emailAuthorized:boolean;zone:string;externalEnabled:boolean;emailReadiness:string;}
export interface Notice{id:string;sourceId:string;type:NotificationKind;channel:NotificationChannel;recipient:string;subject:string;body:string;state:string;attempts:number;code:string|null;scheduledAt:string;createdAt:string;readAt:string|null;}
export interface NotificationPreference{type:NotificationKind;channel:NotificationChannel;enabled:boolean;destination:string|null;consent:string;}
@Injectable({providedIn:'root'})export class NotificationApi{
 private readonly http=inject(HttpClient);private readonly base=inject(API_BASE_URL)+'/notifications';
 context(){return this.http.get<NotificationContext>(this.base+'/context');}inbox(page=0){return this.http.get<Notice[]>(this.base+'/inbox',{params:{page}});}unread(){return this.http.get<{count:number}>(this.base+'/unread-count');}read(id:string){return this.http.post(this.base+'/'+id+'/read',{});}
 history(page:number,state:string){return this.http.get<Notice[]>(this.base+'/history',{params:{page,state}});}attempts(id:string){return this.http.get<{numero:number;resultado:string;codigo:string;creado_en:string}[]>(this.base+'/'+id+'/attempts');}
 action(id:string,action:'retry'|'cancel',reason:string){return this.http.post(this.base+'/'+id+'/'+action,{reason});}
 rule(type:NotificationKind,channel:NotificationChannel,input:object){return this.http.put(this.base+'/rules/'+type+'/'+channel,input);}authorize(input:object){return this.http.put(this.base+'/email-authorization',input);}run(){return this.http.post(this.base+'/run',{});}
 preferences(owner=''){return this.http.get<NotificationPreference[]>(this.base+(owner?'/owners/'+encodeURIComponent(owner):'')+'/preferences');}
 preference(type:NotificationKind,channel:NotificationChannel,input:object,owner=''){return this.http.put(this.base+(owner?'/owners/'+encodeURIComponent(owner):'')+'/preferences/'+type+'/'+channel,input);}
 followUps(){return this.http.get<{id:number;consulta_id:number;programado_en:string;completado_en:string|null}[]>(this.base+'/follow-ups');}followUp(consultationId:string,dueAt:string){return this.http.post<{id:string}>(this.base+'/follow-ups',{consultationId,dueAt});}complete(id:number){return this.http.post(this.base+'/follow-ups/'+id+'/complete',{});}
}
