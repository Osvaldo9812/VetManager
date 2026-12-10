import {DatePipe} from '@angular/common';
import {ChangeDetectionStrategy,ChangeDetectorRef,Component,DestroyRef,inject} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {FormsModule,NgForm} from '@angular/forms';
import {MatButtonModule} from '@angular/material/button';
import {MatCardModule} from '@angular/material/card';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatInputModule} from '@angular/material/input';
import {ActivatedRoute,RouterLink} from '@angular/router';
import {finalize,Observable,skip} from 'rxjs';
import {AuthService} from '../../services/auth-service';
import {SurgicalProcedure,SurgeryApi,SurgeryContext,SurgeryState,SurgerySummary} from '../../services/surgery-api';

@Component({
  imports:[DatePipe,FormsModule,RouterLink,MatButtonModule,MatCardModule,MatFormFieldModule,MatInputModule],
  templateUrl:'./surgery.html',
  styleUrl:'./surgery.scss',
  changeDetection:ChangeDetectionStrategy.OnPush,
})
export class SurgeryPage {
  private readonly api=inject(SurgeryApi);
  private readonly auth=inject(AuthService);
  private readonly route=inject(ActivatedRoute);
  private readonly destroy=inject(DestroyRef);
  private readonly changes=inject(ChangeDetectorRef);
  context?:SurgeryContext;
  detail?:SurgicalProcedure;
  rows:SurgerySummary[]=[];
  pet=this.route.snapshot.queryParamMap.get('mascota');
  state:SurgeryState|''='';
  page=0;more=false;busy=false;error='';notice='';
  plan={consultationId:this.route.snapshot.queryParamMap.get('consulta')??'',procedure:'',startsLocal:'',duration:60};
  schedule={startsLocal:'',duration:60,reason:''};
  stateReason='';
  team={userId:'',role:'',revokeReason:''};
  preoperative={occurredLocal:'',assessment:'',cleared:false,reason:''};
  anesthesia={occurredLocal:'',protocol:'',monitoring:''};
  report={occurredLocal:'',procedure:'',findings:'',complications:'',outcome:'',correctionReason:''};
  postoperative={occurredLocal:'',evolution:'',plan:''};
  upload={category:'ATTACHMENT',signedBy:'',signedLocal:''};
  file:File|null=null;
  readonly labels:Record<SurgeryState,string>={SCHEDULED:'Programada',IN_PROGRESS:'En curso',COMPLETED:'Completada',CANCELLED:'Cancelada'};
  readonly eventLabels:Record<string,string>={CREATED:'Programación',RESCHEDULED:'Reprogramación',STATUS_CHANGED:'Cambio de estado',
    TEAM_ASSIGNED:'Asignación de equipo',TEAM_REVOKED:'Revocación de equipo',PREOPERATIVE:'Evaluación preoperatoria',
    ANESTHESIA:'Anestesia',REPORT:'Reporte quirúrgico',POSTOPERATIVE:'Seguimiento posoperatorio',DOCUMENT_ADDED:'Documento adjunto'};

  constructor(){
    this.loadContext();this.loadHistory();
    this.route.queryParamMap.pipe(skip(1),takeUntilDestroyed(this.destroy)).subscribe(params=>{
      this.pet=params.get('mascota');this.plan.consultationId=params.get('consulta')??'';
      this.detail=undefined;this.page=0;this.rows=[];this.loadHistory();this.changes.markForCheck();
    });
  }
  canPlan(){return this.auth.user()?.permissions.includes('SURGERY_WRITE')??false;}
  hasEvent(type:string){return this.detail?.events.some(event=>event.type===type)??false;}
  open(id:string):void{this.run(this.api.get(id),value=>this.show(value,true));}
  create(form:NgForm):void{
    if(form.invalid)return;
    const start=this.instant(this.plan.startsLocal);if(!start)return;
    this.run(this.api.plan(this.plan.consultationId,this.plan.procedure,start,this.plan.duration),value=>{
      this.show(value,true);this.notice='Cirugía programada.';this.loadHistory();
    });
  }
  reschedule(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const start=this.instant(this.schedule.startsLocal);if(!start)return;
    this.run(this.api.reschedule(this.detail.surgery.id,this.detail.surgery.version,start,this.schedule.duration,this.schedule.reason),
      value=>{this.show(value,false);this.notice='Reprogramación registrada.';this.loadHistory();});
  }
  changeState(state:SurgeryState):void{
    if(!this.detail)return;
    this.run(this.api.state(this.detail.surgery.id,this.detail.surgery.version,state,this.stateReason),value=>{
      this.show(value,false);this.stateReason='';this.notice='Estado registrado.';this.loadHistory();
      if(state==='IN_PROGRESS'){
        const now=this.localNow();this.anesthesia.occurredLocal=now;this.report.occurredLocal=now;this.postoperative.occurredLocal=now;
      }
    });
  }
  assign(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    this.run(this.api.assign(this.detail.surgery.id,this.detail.surgery.version,this.team.userId,this.team.role),
      value=>{this.show(value,false);this.team.userId='';this.team.role='';this.notice='Integrante asignado.';});
  }
  revoke(member:string):void{
    if(!this.detail||!this.team.revokeReason.trim())return;
    this.run(this.api.revoke(this.detail.surgery.id,this.detail.surgery.version,member,this.team.revokeReason),
      value=>{this.show(value,false);this.team.revokeReason='';this.notice='Asignación revocada.';});
  }
  savePreoperative(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const occurredAt=this.instant(this.preoperative.occurredLocal);if(!occurredAt)return;
    const {occurredLocal,...fields}=this.preoperative;
    this.run(this.api.preoperative(this.detail.surgery.id,{...fields,occurredAt}),value=>{
      this.show(value,false);this.notice='Evaluación registrada.';
      this.preoperative={occurredLocal:this.localNow(),assessment:'',cleared:false,reason:''};
    });
  }
  saveAnesthesia(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const occurredAt=this.instant(this.anesthesia.occurredLocal);if(!occurredAt)return;
    const {occurredLocal,...fields}=this.anesthesia;
    this.run(this.api.anesthesia(this.detail.surgery.id,{...fields,occurredAt}),value=>{
      this.show(value,false);this.notice='Registro anestésico conservado.';
      this.anesthesia={occurredLocal:this.localNow(),protocol:'',monitoring:''};
    });
  }
  saveReport(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const occurredAt=this.instant(this.report.occurredLocal);if(!occurredAt)return;
    const {occurredLocal,...fields}=this.report;
    this.run(this.api.report(this.detail.surgery.id,{...fields,occurredAt}),value=>{
      this.show(value,false);this.notice='Reporte conservado.';
      this.report={occurredLocal:this.localNow(),procedure:'',findings:'',complications:'',outcome:'',correctionReason:''};
    });
  }
  savePostoperative(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const occurredAt=this.instant(this.postoperative.occurredLocal);if(!occurredAt)return;
    const {occurredLocal,...fields}=this.postoperative;
    this.run(this.api.postoperative(this.detail.surgery.id,{...fields,occurredAt}),value=>{
      this.show(value,false);this.notice='Seguimiento posoperatorio registrado.';
      this.postoperative={occurredLocal:this.localNow(),evolution:'',plan:''};
    });
  }
  pick(event:Event):void{
    const input=event.target as HTMLInputElement;this.file=input.files?.[0]??null;input.value='';
  }
  attach(form:NgForm):void{
    if(!this.detail||!this.file||form.invalid)return;
    if(!this.file.size||this.file.size>2*1024*1024){this.error='Adjunta un documento de hasta 2 MiB.';return;}
    const signedAt=this.upload.category==='CONSENT'?this.instant(this.upload.signedLocal):'';
    if(signedAt===null)return;
    this.run(this.api.upload(this.detail.surgery.id,this.file,this.upload.category,this.upload.signedBy,signedAt),value=>{
      this.show(value,false);this.file=null;this.notice='Documento protegido registrado.';
    });
  }
  download(id:string,name:string):void{
    if(!this.detail)return;
    this.run(this.api.download(this.detail.surgery.id,id),blob=>{
      const url=URL.createObjectURL(blob),link=document.createElement('a');
      link.href=url;link.download=name;link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
    });
  }
  filter():void{this.page=0;this.loadHistory();}
  pageBy(delta:number):void{this.page+=delta;this.loadHistory();}
  private show(value:SurgicalProcedure,reset:boolean):void{
    this.detail=value;
    if(reset){
      const now=this.localNow(),start=new Date(value.surgery.schedule.startsAt);
      this.schedule={startsLocal:new Date(start.getTime()-start.getTimezoneOffset()*60000).toISOString().slice(0,23),
        duration:(Date.parse(value.surgery.schedule.endsAt)-start.getTime())/60000,reason:''};
      this.preoperative={occurredLocal:now,assessment:'',cleared:false,reason:''};
      this.anesthesia={occurredLocal:now,protocol:'',monitoring:''};
      this.report={occurredLocal:now,procedure:'',findings:'',complications:'',outcome:'',correctionReason:''};
      this.postoperative={occurredLocal:now,evolution:'',plan:''};
      this.team={userId:'',role:'',revokeReason:''};this.stateReason='';
      this.upload={category:'ATTACHMENT',signedBy:'',signedLocal:now};this.file=null;
    }
  }
  private loadContext():void{
    this.api.context().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:value=>{this.context=value;this.changes.markForCheck();},error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }
  private loadHistory():void{
    const pet=this.pet,state=this.state,page=this.page;
    this.api.history(page,state,pet??undefined).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:value=>{if(this.pet===pet&&this.state===state&&this.page===page){this.more=value.length>20;this.rows=value.slice(0,20);}this.changes.markForCheck();},
      error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }
  private instant(value:string):string|null{
    const date=new Date(value);if(!Number.isFinite(date.getTime())){this.error='Indica fecha y hora válidas.';return null;}
    return date.toISOString();
  }
  private localNow(){const date=new Date();return new Date(date.getTime()-date.getTimezoneOffset()*60000).toISOString().slice(0,23);}
  private run<T>(request:Observable<T>,done:(value:T)=>void):void{
    if(this.busy)return;this.busy=true;this.error='';this.notice='';
    request.pipe(takeUntilDestroyed(this.destroy),finalize(()=>{this.busy=false;this.changes.markForCheck();}))
      .subscribe({next:done,error:failure=>{this.error=failure.message;}});
  }
}
