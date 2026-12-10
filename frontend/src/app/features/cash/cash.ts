import {DecimalPatterns,DecimalValidator} from '../../shared/validation/decimal-validator';
import {DatePipe} from '@angular/common';import {ChangeDetectionStrategy,ChangeDetectorRef,Component,DestroyRef,inject} from '@angular/core';import {takeUntilDestroyed} from '@angular/core/rxjs-interop';import {FormsModule,NgForm} from '@angular/forms';import {RouterLink} from '@angular/router';
import {MatButtonModule} from '@angular/material/button';import {MatCardModule} from '@angular/material/card';import {MatFormFieldModule} from '@angular/material/form-field';import {MatInputModule} from '@angular/material/input';import {Observable,finalize} from 'rxjs';
import {AuthService} from '../../services/auth-service';import {PosApi,CashContext,CashSession,Cut,CashRegister,PaymentMethod} from '../../services/pos-api';
@Component({imports:[DecimalValidator,DatePipe,FormsModule,RouterLink,MatButtonModule,MatCardModule,MatFormFieldModule,MatInputModule],templateUrl:'./cash.html',styleUrl:'../sales/sales.scss',changeDetection:ChangeDetectionStrategy.OnPush})
export class CashPage{
 private readonly api=inject(PosApi);private readonly auth=inject(AuthService);private readonly destroy=inject(DestroyRef);private readonly changes=inject(ChangeDetectorRef);
 context?:CashContext;cut?:Cut;sessions:CashSession[]=[];page=0;more=false;busy=false;error='';notice='';
 openRegister='';opening='';counted='';closeReason='';direction='DEPOSIT';moveAmount='';moveReason='';
 openKey=this.uuid();closeKey=this.uuid();moveKey=this.uuid();readonly moneyPattern=DecimalPatterns.amount;
 registerId:string|null=null;registerEditing=false;register={name:'',active:true,expectedVersion:0,reason:''};
 methodId:string|null=null;method={name:'',active:true,expectedVersion:0,reason:''};
 constructor(){this.loadContext();this.loadSessions();}
 uuid(){return crypto.randomUUID();}can(p:string){return this.auth.user()?.permissions.includes(p)??false;}
 ownOpen(){return this.cut?.session.state==='OPEN'&&this.cut.session.cashierId===this.auth.user()?.id;}
 open(form:NgForm){if(form.invalid)return;this.run(this.api.open(this.openKey,this.openRegister,this.opening),c=>{this.show(c);this.openRegister='';this.opening='';this.openKey=this.uuid();this.refresh();this.notice='Turno abierto con fondo inicial registrado.';});}
 load(id:string){this.run(this.api.cut(id),c=>this.show(c));}
 private show(c:Cut){this.cut=c;this.counted='';this.closeReason='';this.moveAmount='';this.moveReason='';this.closeKey=this.uuid();this.moveKey=this.uuid();}
 close(form:NgForm){if(!this.cut||form.invalid)return;this.run(this.api.close(this.cut.session.id,this.closeKey,this.cut.session.version,this.counted,this.closeReason),c=>{this.show(c);this.refresh();this.notice='Corte cerrado con diferencia registrada.';});}
 move(form:NgForm){if(!this.cut||form.invalid)return;this.run(this.api.cashMovement(this.cut.session.id,this.moveKey,this.cut.session.version,this.direction,this.moveAmount,this.moveReason),c=>{this.show(c);this.refresh();this.notice='Movimiento manual registrado.';});}
 editRegister(r:CashRegister|null){this.registerId=r?.id??null;this.registerEditing=true;this.register=r?{name:r.name,active:r.active,expectedVersion:r.version,reason:''}:{name:'',active:true,expectedVersion:0,reason:''};}
 saveRegister(form:NgForm){if(form.invalid)return;this.run(this.api.register(this.registerId,this.register),()=>{this.registerEditing=false;this.loadContext();this.notice='Caja configurada.';});}
 editMethod(m:PaymentMethod){this.methodId=m.id;this.method={name:m.name,active:m.active,expectedVersion:m.version,reason:''};}
 saveMethod(form:NgForm){if(!this.methodId||form.invalid)return;this.run(this.api.method(this.methodId,this.method),()=>{this.methodId=null;this.loadContext();this.notice='Método actualizado; se conserva su naturaleza de efectivo.';});}
 reload(){if(this.cut)this.load(this.cut.session.id);this.refresh();}
 refresh(){this.loadContext();this.loadSessions();}
 pageBy(delta:number){this.page+=delta;this.loadSessions();}
 private loadContext(){this.api.cashContext().pipe(takeUntilDestroyed(this.destroy)).subscribe({next:c=>{this.context=c;this.changes.markForCheck();},error:e=>this.fail(e)});}
 private loadSessions(){const page=this.page;this.api.sessions(page).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:s=>{if(page===this.page){this.sessions=s.slice(0,20);this.more=s.length>20;}this.changes.markForCheck();},error:e=>this.fail(e)});}
 print(){window.print();}
 private fail(e:Error){this.error=e.message;this.changes.markForCheck();}
 private run<T>(request:Observable<T>,done:(v:T)=>void){if(this.busy)return;this.busy=true;this.error='';this.notice='';request.pipe(takeUntilDestroyed(this.destroy),finalize(()=>{this.busy=false;this.changes.markForCheck();})).subscribe({next:done,error:e=>this.fail(e)});}
}
