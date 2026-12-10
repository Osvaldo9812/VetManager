import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy,ChangeDetectorRef,Component,DestroyRef,inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule,NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute,RouterLink } from '@angular/router';
import { finalize,Observable,skip } from 'rxjs';
import { AuthService } from '../../services/auth-service';
import { DischargeInput,Hospitalization,HospitalizationApi,HospitalizationContext,HospitalizationState,HospitalizationSummary } from '../../services/hospitalization-api';

@Component({
  imports:[DatePipe,FormsModule,RouterLink,MatButtonModule,MatCardModule,MatFormFieldModule,MatInputModule],
  templateUrl:'./hospitalization.html',
  styleUrl:'./hospitalization.scss',
  changeDetection:ChangeDetectionStrategy.OnPush,
})
export class HospitalizationPage {
  private readonly api=inject(HospitalizationApi);
  private readonly auth=inject(AuthService);
  private readonly route=inject(ActivatedRoute);
  private readonly destroy=inject(DestroyRef);
  private readonly changes=inject(ChangeDetectorRef);
  context?:HospitalizationContext;
  detail?:Hospitalization;
  rows:HospitalizationSummary[]=[];
  pet=this.route.snapshot.queryParamMap.get('mascota');
  admission={consultationId:this.route.snapshot.queryParamMap.get('consulta')??'',kennelId:'',reason:''};
  state:HospitalizationState='ACTIVE';
  page=0;
  more=false;
  busy=false;
  error='';
  notice='';
  transferKennel='';
  newKennel={code:'',description:''};
  monitoring={occurredLocal:'',weight:null as number|null,temperature:null as number|null,
    heartRate:null as number|null,respiratoryRate:null as number|null,notes:''};
  feeding={occurredLocal:'',food:'',amount:null as string|null,unit:'',tolerance:'',notes:''};
  medication={occurredLocal:'',prescriptionItemId:'',dose:null as string|null,notes:''};
  discharge:DischargeInput={condition:'',summary:'',instructions:'',followUpDate:null};
  confirmingDischarge=false;
  readonly vitalFields=[
    {key:'weight',label:'Peso (kg)',min:0.001,max:99999.999,step:0.001},
    {key:'temperature',label:'Temperatura (°C)',min:0.1,max:100,step:0.01},
    {key:'heartRate',label:'Frecuencia cardíaca (lpm)',min:1,max:3000,step:1},
    {key:'respiratoryRate',label:'Frecuencia respiratoria (rpm)',min:1,max:3000,step:1},
  ] as const;

  constructor(){
    this.loadContext();
    if(this.canRead())this.loadHistory();
    this.route.queryParamMap.pipe(skip(1),takeUntilDestroyed(this.destroy)).subscribe(params=>{
      this.pet=params.get('mascota');
      this.admission={consultationId:params.get('consulta')??'',kennelId:'',reason:''};
      this.detail=undefined;
      this.rows=[];
      this.page=0;
      if(this.canRead())this.loadHistory();
      this.changes.markForCheck();
    });
  }
  canRead(){return this.has('HOSPITALIZATION_READ');}
  canManage(){return this.has('HOSPITALIZATION_WRITE');}
  canConfigure(){return this.has('HOSPITALIZATION_CONFIG');}
  freeKennels(){return this.context?.kennels.filter(kennel=>kennel.active&&!kennel.occupied)??[];}
  selectedOrder(){return this.detail?.orders.find(order=>order.id===this.medication.prescriptionItemId);}

  open(id:string):void{
    this.run(this.api.get(id),value=>this.show(value,true));
  }

  admit(form:NgForm):void{
    if(form.invalid)return;
    this.run(this.api.admit(this.admission.consultationId,this.admission.kennelId,this.admission.reason),value=>{
      this.show(value,true);
      this.admission={consultationId:'',kennelId:'',reason:''};
      this.notice='Ingreso registrado.';
      this.refreshPanel();
    });
  }

  transfer():void{
    if(!this.detail||!this.transferKennel)return;
    this.run(this.api.transfer(this.detail.patient.id,this.transferKennel),value=>{
      this.show(value,false);this.transferKennel='';this.notice='Cambio de jaula registrado.';this.refreshPanel();
    });
  }

  monitor(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const occurredAt=this.date(this.monitoring.occurredLocal);
    if(!occurredAt)return;
    const {occurredLocal,...fields}=this.monitoring;
    this.run(this.api.monitor(this.detail.patient.id,{...fields,occurredAt}),value=>{
      this.show(value,false);
      this.monitoring={occurredLocal:this.localNow(),weight:null,temperature:null,heartRate:null,respiratoryRate:null,notes:''};
      this.notice='Seguimiento registrado.';
    });
  }

  feed(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const occurredAt=this.date(this.feeding.occurredLocal);
    if(!occurredAt)return;
    const {occurredLocal,...fields}=this.feeding;
    this.run(this.api.feed(this.detail.patient.id,{...fields,occurredAt}),value=>{
      this.show(value,false);this.feeding={occurredLocal:this.localNow(),food:'',amount:null,unit:'',tolerance:'',notes:''};
      this.notice='Alimentación registrada.';
    });
  }

  medicate(form:NgForm):void{
    if(!this.detail||form.invalid)return;
    const occurredAt=this.date(this.medication.occurredLocal);
    if(!occurredAt)return;
    const {occurredLocal,...fields}=this.medication;
    this.run(this.api.medicate(this.detail.patient.id,{...fields,occurredAt}),value=>{
      this.show(value,false);this.medication={occurredLocal:this.localNow(),prescriptionItemId:'',dose:null,notes:''};
      this.notice='Administración registrada.';
    });
  }

  dischargePatient(form:NgForm):void{
    if(!this.detail||form.invalid||!this.confirmingDischarge)return;
    this.run(this.api.discharge(this.detail.patient.id,{...this.discharge,followUpDate:this.discharge.followUpDate||null}),value=>{
      this.show(value,false);this.confirmingDischarge=false;this.notice='Alta hospitalaria registrada.';this.refreshPanel();
    });
  }

  createKennel(form:NgForm):void{
    if(form.invalid)return;
    this.run(this.api.addKennel(this.newKennel.code,this.newKennel.description),()=>{
      this.newKennel={code:'',description:''};this.notice='Jaula registrada.';this.loadContext();
    });
  }

  kennelStatus(id:string,active:boolean):void{
    this.run(this.api.kennelStatus(id,active),()=>{this.notice='Disponibilidad actualizada.';this.loadContext();});
  }

  filter():void{this.page=0;this.loadHistory();}
  pageBy(delta:number):void{this.page+=delta;this.loadHistory();}

  private show(value:Hospitalization,reset:boolean):void{
    this.detail=value;
    if(reset){
      const occurredLocal=this.localNow();
      this.monitoring={occurredLocal,weight:null,temperature:null,heartRate:null,respiratoryRate:null,notes:''};
      this.feeding={occurredLocal,food:'',amount:null,unit:'',tolerance:'',notes:''};
      this.medication={occurredLocal,prescriptionItemId:'',dose:null,notes:''};
      this.discharge={condition:'',summary:'',instructions:'',followUpDate:null};
      this.transferKennel='';this.confirmingDischarge=false;
    }
  }

  private refreshPanel():void{this.loadContext();if(this.canRead())this.loadHistory();}
  private loadContext():void{
    this.api.context().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:value=>{this.context=value;this.changes.markForCheck();},
      error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }
  private loadHistory():void{
    const pet=this.pet,state=this.state,page=this.page;
    this.api.history(page,state,pet??undefined).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:value=>{
        if(this.pet===pet&&this.state===state&&this.page===page){this.more=value.length>20;this.rows=value.slice(0,20);}
        this.changes.markForCheck();
      },
      error:failure=>{this.error=failure.message;this.changes.markForCheck();},
    });
  }
  private date(value:string):string|null{
    const date=new Date(value);
    if(!Number.isFinite(date.getTime())||date.getTime()>Date.now()){
      this.error='Indica una fecha y hora válidas que no sean futuras.';return null;
    }
    return date.toISOString();
  }
  private localNow():string{
    const date=new Date();
    return new Date(date.getTime()-date.getTimezoneOffset()*60000).toISOString().slice(0,23);
  }
  private has(permission:string){return this.auth.user()?.permissions.includes(permission)??false;}
  private run<T>(request:Observable<T>,done:(value:T)=>void):void{
    if(this.busy)return;
    this.busy=true;this.error='';this.notice='';
    request.pipe(takeUntilDestroyed(this.destroy),finalize(()=>{this.busy=false;this.changes.markForCheck();}))
      .subscribe({next:done,error:failure=>{this.error=failure.message;}});
  }
}
