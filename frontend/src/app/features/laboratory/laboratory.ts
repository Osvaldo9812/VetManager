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
import {CatalogKind,LabContext,LabDetail,LabReference,LabState,LabSummary,LaboratoryApi,ReviewDecision,ValueInput} from '../../services/laboratory-api';

@Component({
  imports:[DatePipe,FormsModule,RouterLink,MatButtonModule,MatCardModule,MatFormFieldModule,MatInputModule],
  templateUrl:'./laboratory.html',
  styleUrl:'./laboratory.scss',
  changeDetection:ChangeDetectionStrategy.OnPush,
})
export class LaboratoryPage{
  private readonly api=inject(LaboratoryApi);
  private readonly auth=inject(AuthService);
  private readonly route=inject(ActivatedRoute);
  private readonly destroy=inject(DestroyRef);
  private readonly changes=inject(ChangeDetectorRef);
  context?:LabContext;
  detail?:LabDetail;
  rows:LabSummary[]=[];
  pet=this.route.snapshot.queryParamMap.get('mascota');
  state:LabState|''='';
  page=0;more=false;busy=false;error='';notice='';
  request={consultationId:this.route.snapshot.queryParamMap.get('consulta')??'',studyId:'',methodId:'',laboratoryId:'',assignedTo:'',reason:''};
  sample={code:'',sampleTypeId:'',collectedLocal:'',notes:''};
  result={observedLocal:'',notes:'',correctionReason:''};
  values:ValueInput[]=[];
  review={decision:'' as ReviewDecision|'',comment:''};
  cancelReason='';
  file:File|null=null;
  name={kind:'LABORATORY' as CatalogKind,name:''};
  study={code:'',name:'',sampleTypeId:''};
  test={studyId:'',code:'',name:''};
  reference={testId:'',speciesId:'',methodId:'',laboratoryId:'',unit:'',lower:'',upper:'',text:''};
  readonly labels:Record<LabState,string>={REQUESTED:'Solicitado',COLLECTED:'Recolectado',PROCESSING:'Procesando',COMPLETED:'Completado',CANCELLED:'Cancelado'};
  readonly decisions:Record<ReviewDecision,string>={ACCEPTED:'Validado por el veterinario',REQUIRES_CORRECTION:'Requiere corrección del informe'};
  readonly events:Record<string,string>={REQUESTED:'Solicitud',SAMPLE_COLLECTED:'Recolección',STATUS_CHANGED:'Cambio de estado',
    RESULT_RECORDED:'Resultado registrado',REVIEWED:'Revisión veterinaria',DOCUMENT_ADDED:'Documento adjunto'};

  constructor(){
    this.loadContext();if(this.canRead())this.loadHistory();
    this.route.queryParamMap.pipe(skip(1),takeUntilDestroyed(this.destroy)).subscribe(params=>{
      this.pet=params.get('mascota');this.request.consultationId=params.get('consulta')??'';
      this.detail=undefined;this.page=0;this.rows=[];if(this.canRead())this.loadHistory();this.changes.markForCheck();
    });
  }
  canRead(){return this.has('LAB_READ');}
  canRequest(){return this.has('LAB_REQUEST');}
  canConfigure(){return this.has('LAB_CONFIG');}
  studyTests(){return this.context?.tests.filter(test=>test.studyId===this.request.studyId)??[];}
  nameOf(id:string,kind:'species'|'sampleTypes'|'methods'|'laboratories'){
    return this.context?.[kind].find(option=>option.id===id)?.name??id;
  }
  currentReference(){
    return this.context?.references.find(item=>item.testId===this.reference.testId&&item.speciesId===this.reference.speciesId
      &&item.methodId===this.reference.methodId&&item.laboratoryId===this.reference.laboratoryId);
  }
  referenceFor(testId:string):LabReference|undefined{
    const order=this.detail?.order;
    if(!order)return undefined;
    return this.context?.references.find(item=>item.testId===testId&&item.speciesId===order.speciesId
      &&item.methodId===order.methodId&&item.laboratoryId===order.laboratoryId);
  }
  testName(id:string){return this.detail?.tests.find(test=>test.id===id)?.name??this.context?.tests.find(test=>test.id===id)?.name??id;}
  studyName(id:string){
    const study=this.context?.studies.find(study=>study.id===id);
    return study?study.name+' · '+study.code:id;
  }
  referenceKeyChanged():void{this.reference.unit='';this.reference.lower='';this.reference.upper='';this.reference.text='';}
  copyReference():void{
    const value=this.currentReference();if(!value)return;
    this.reference={...this.reference,unit:value.unit,lower:value.lower??'',upper:value.upper??'',text:value.text??''};
  }
  create(form:NgForm):void{
    if(form.invalid)return;const value=this.request;
    this.run(this.api.request(value.consultationId,value.studyId,value.methodId,value.laboratoryId,value.assignedTo||null,value.reason),
      detail=>{this.show(detail,true);this.notice='Solicitud registrada.';this.loadHistory();});
  }
  open(id:string):void{this.run(this.api.get(id),detail=>this.show(detail,true));}
  changeState(state:LabState):void{
    if(!this.detail)return;
    this.run(this.api.state(this.detail.order.id,this.detail.order.version,state,this.cancelReason),detail=>{
      this.show(detail,false);this.cancelReason='';this.notice='Estado registrado.';this.loadHistory();
      if(state==='PROCESSING')this.result.observedLocal=this.localNow();
    });
  }
  collect(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const date=this.instant(this.sample.collectedLocal);if(!date)return;
    this.run(this.api.sample(this.detail.order.id,this.sample.code,this.sample.sampleTypeId,date,this.sample.notes),detail=>{
      this.show(detail,false);this.sample.code='';this.sample.notes='';this.sample.collectedLocal=this.localNow();
      this.notice='Muestra registrada.';this.loadHistory();
    });
  }
  saveResult(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const date=this.instant(this.result.observedLocal);if(!date)return;
    this.run(this.api.result(this.detail.order.id,{expectedVersion:this.detail.results[0]?.version??0,observedAt:date,
      values:this.values.map(value=>({...value})),notes:this.result.notes,correctionReason:this.result.correctionReason}),detail=>{
      this.show(detail,false);this.result.correctionReason='';this.notice='Resultados conservados con su referencia.';
    });
  }
  copyResults():void{
    const latest=this.detail?.results[0];if(!latest)return;
    this.values=latest.values.map(value=>({testId:value.testId,value:value.value,unit:value.unit}));
    this.result.notes=latest.notes??'';this.result.observedLocal=this.localNow();
  }
  saveReview(form:NgForm):void{
    if(!this.detail||!this.review.decision||form.invalid)return;
    this.run(this.api.review(this.detail.order.id,this.detail.results[0].version,this.review.decision,this.review.comment),detail=>{
      this.show(detail,false);this.review={decision:'',comment:''};this.notice='Revisión veterinaria registrada.';
    });
  }
  pick(event:Event):void{const input=event.target as HTMLInputElement;this.file=input.files?.[0]??null;input.value='';}
  attach():void{
    if(!this.detail||!this.file)return;
    if(!this.file.size||this.file.size>2*1024*1024){this.error='Adjunta un archivo de hasta 2 MiB.';return;}
    this.run(this.api.upload(this.detail.order.id,this.file),detail=>{this.show(detail,false);this.file=null;this.notice='Documento protegido registrado.';});
  }
  download(id:string,name:string):void{
    if(!this.detail)return;
    this.run(this.api.download(this.detail.order.id,id),blob=>{
      const url=URL.createObjectURL(blob),link=document.createElement('a');link.href=url;link.download=name;link.click();
      setTimeout(()=>URL.revokeObjectURL(url),1000);
    });
  }
  saveName(form:NgForm):void{
    if(form.invalid)return;this.run(this.api.name(this.name.kind,this.name.name),()=>{
      this.name.name='';this.notice='Catálogo actualizado.';this.loadContext();
    });
  }
  saveStudy(form:NgForm):void{
    if(form.invalid)return;this.run(this.api.study(this.study.code,this.study.name,this.study.sampleTypeId),()=>{
      this.study={code:'',name:'',sampleTypeId:''};this.notice='Estudio agregado.';this.loadContext();
    });
  }
  saveTest(form:NgForm):void{
    if(form.invalid)return;this.run(this.api.test(this.test.studyId,this.test.code,this.test.name),()=>{
      this.test.code='';this.test.name='';this.notice='Prueba agregada.';this.loadContext();
    });
  }
  saveReference(form:NgForm):void{
    if(form.invalid)return;
    this.run(this.api.reference({...this.reference,expectedVersion:this.currentReference()?.version??0,
      lower:this.reference.lower||null,upper:this.reference.upper||null,text:this.reference.text||null}),()=>{
      this.notice='Nueva versión de referencia guardada.';this.loadContext();
    });
  }
  filter():void{this.page=0;this.loadHistory();}
  pageBy(delta:number):void{this.page+=delta;this.loadHistory();}
  private show(detail:LabDetail,reset:boolean):void{
    this.detail=detail;
    if(reset){
      const now=this.localNow();
      this.sample={code:'',sampleTypeId:detail.order.sampleTypeId,collectedLocal:now,notes:''};
      this.result={observedLocal:now,notes:'',correctionReason:''};
      this.values=detail.tests.map(test=>({testId:test.id,value:'',unit:this.referenceFor(test.id)?.unit??''}));
      this.review={decision:'',comment:''};this.cancelReason='';this.file=null;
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
    const date=new Date(value);if(!Number.isFinite(date.getTime())){this.error='Indica una fecha y hora válidas.';return null;}return date.toISOString();
  }
  private localNow(){const date=new Date();return new Date(date.getTime()-date.getTimezoneOffset()*60000).toISOString().slice(0,23);}
  private has(permission:string){return this.auth.user()?.permissions.includes(permission)??false;}
  private run<T>(request:Observable<T>,done:(value:T)=>void):void{
    if(this.busy)return;this.busy=true;this.error='';this.notice='';
    request.pipe(takeUntilDestroyed(this.destroy),finalize(()=>{this.busy=false;this.changes.markForCheck();}))
      .subscribe({next:done,error:failure=>{this.error=failure.message;}});
  }
}
