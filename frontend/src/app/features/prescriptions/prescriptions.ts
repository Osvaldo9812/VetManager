import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, ChangeDetectorRef, Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule, NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { finalize,Observable,skip } from 'rxjs';
import { AuthService } from '../../services/auth-service';
import { Clinic,Prescription,PrescriptionApi,PrescriptionContent,PrescriptionContext,PrescriptionItem,PrescriptionSummary } from '../../services/prescription-api';

@Component({
  imports:[DatePipe,FormsModule,RouterLink,MatButtonModule,MatCardModule,MatFormFieldModule,MatInputModule],
  templateUrl:'./prescriptions.html',
  styleUrl:'./prescriptions.scss',
  changeDetection:ChangeDetectionStrategy.OnPush,
})
export class Prescriptions {
  private readonly api=inject(PrescriptionApi);
  private readonly auth=inject(AuthService);
  private readonly route=inject(ActivatedRoute);
  private readonly destroy=inject(DestroyRef);
  private readonly changes=inject(ChangeDetectorRef);
  private readonly urls=new Set<string>();
  context?:PrescriptionContext;
  detail?:Prescription;
  history:PrescriptionSummary[]=[];
  latestVersion=1;
  page=0;
  more=false;
  busy=false;
  error='';
  notice='';
  editing=false;
  correctionId:string|null=null;
  correctionVersion=0;
  correctionReason='';
  consultationId=this.route.snapshot.queryParamMap.get('consulta')??'';
  pet=this.route.snapshot.queryParamMap.get('mascota');
  clinic:Clinic={name:'',address:'',contact:''};
  registration='';
  content:PrescriptionContent={treatment:{instructions:''},items:[this.blankItem()]};

  constructor() {
    this.loadContext();
    if (this.canRead()) this.loadHistory();
    this.route.queryParamMap.pipe(skip(1),takeUntilDestroyed(this.destroy)).subscribe(params=>{
      this.consultationId=params.get('consulta')??'';
      this.pet=params.get('mascota');
      this.detail=undefined;
      this.editing=false;
      this.page=0;
      if (this.canRead()) this.loadHistory();
      this.changes.markForCheck();
    });
    this.destroy.onDestroy(()=>this.urls.forEach(url=>URL.revokeObjectURL(url)));
  }

  canRead() { return this.has('PRESCRIPTION_READ'); }
  canWrite() { return this.has('PRESCRIPTION_WRITE'); }
  canConfigure() { return this.has('PRESCRIPTION_CONFIG'); }
  canCorrect() {
    return this.canWrite() && !!this.detail && this.detail.version===this.latestVersion
      && !!this.context?.consultations.some(visit=>visit.id===this.detail?.consultationId);
  }
  versions() { return Array.from({length:this.latestVersion},(_,index)=>index+1); }

  start():void {
    this.correctionId=null;
    this.correctionReason='';
    this.content={treatment:{instructions:''},items:[this.blankItem()]};
    this.editing=true;
    this.error='';
  }

  correct():void {
    if (!this.detail || !this.canCorrect()) return;
    this.correctionId=this.detail.id;
    this.correctionVersion=this.detail.version;
    this.correctionReason='';
    this.content=structuredClone({treatment:this.detail.treatment,items:this.detail.items});
    this.editing=true;
  }

  addItem():void {
    if (this.content.items.length<20) this.content.items.push(this.blankItem());
  }

  removeItem(index:number):void {
    if (this.content.items.length>1) this.content.items.splice(index,1);
  }

  emit(form:NgForm):void {
    if (form.invalid) return;
    const content:PrescriptionContent={
      treatment:{instructions:this.content.treatment.instructions.trim()},
      items:this.content.items.map(item=>({...item,schedule:{...item.schedule,
        startsOn:item.schedule.startsOn||null,endsOn:item.schedule.endsOn||null}})),
    };
    const request=this.correctionId
      ? this.api.correct(this.correctionId,this.correctionVersion,this.correctionReason,content)
      : this.api.issue(this.consultationId,content);
    this.run(request,result=>{
      this.detail=result;
      this.latestVersion=result.version;
      this.editing=false;
      this.notice='Receta emitida y PDF conservado.';
      if (this.canRead()) this.loadHistory();
    });
  }

  open(id:string,version?:number):void {
    this.run(this.api.get(id,version),value=>{
      if (this.detail?.id!==id || version===undefined) this.latestVersion=value.version;
      this.detail=value;
      this.editing=false;
    });
  }

  pdf(print:boolean):void {
    if (!this.detail || this.busy) return;
    const prescription=this.detail;
    const target=print?window.open('','_blank'):null;
    if (print && !target) { this.error='Permite la pestaña del PDF para imprimir.'; return; }
    if (target) target.opener=null;
    this.run(this.api.pdf(prescription.id,prescription.version),blob=>{
      const url=URL.createObjectURL(blob);
      this.urls.add(url);
      if (target) {
        target.location.href=url;
      } else {
        const link=document.createElement('a');
        link.href=url;
        link.download='receta-'+prescription.id+'-v'+prescription.version+'.pdf';
        link.click();
      }
    },()=>target?.close());
  }

  saveClinic(form:NgForm):void {
    if (form.invalid || !this.context) return;
    this.run(this.api.settings(this.clinic,this.context.settings.version),value=>{
      this.context!.settings=value;
      this.notice='Datos de clínica guardados.';
    });
  }

  saveProfile(form:NgForm):void {
    if (form.invalid) return;
    this.run(this.api.profile(this.registration),value=>{
      this.context!.profile=value;
      this.notice='Registro profesional guardado.';
    });
  }

  pageBy(delta:number):void { this.page+=delta; this.loadHistory(); }

  private loadContext():void {
    this.api.context().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:data=>{
        this.context=data;
        this.clinic=data.settings.clinic?{...data.settings.clinic}:{name:'',address:'',contact:''};
        this.registration=data.profile?.registration??'';
        this.changes.markForCheck();
      },
      error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }

  private loadHistory():void {
    const pet=this.pet,page=this.page;
    this.api.history(page,pet??undefined).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:rows=>{
        if (this.pet===pet && this.page===page) {this.more=rows.length>20;this.history=rows.slice(0,20);}
        this.changes.markForCheck();
      },
      error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }

  private has(permission:string) {return this.auth.user()?.permissions.includes(permission)??false;}
  private blankItem():PrescriptionItem {
    return {medicine:'',dose:null,unit:'',route:'',schedule:{frequency:'',duration:'',startsOn:null,endsOn:null},instructions:''};
  }

  private run<T>(request:Observable<T>,done:(value:T)=>void,failed?:()=>void):void {
    if (this.busy) return;
    this.busy=true;this.error='';this.notice='';
    request.pipe(takeUntilDestroyed(this.destroy),finalize(()=>{this.busy=false;this.changes.markForCheck();}))
      .subscribe({next:done,error:failure=>{failed?.();this.error=failure.message;}});
  }
}
