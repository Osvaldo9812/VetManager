import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, ChangeDetectorRef, Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule, NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute } from '@angular/router';
import { finalize, Observable, skip } from 'rxjs';
import { PetSummary } from '../../models/pet';
import { AuthService } from '../../services/auth-service';
import { PetApi } from '../../services/pet-api';
import { PreventiveApi, PreventiveApplication, PreventiveCatalog, PreventiveDue, PreventiveProduct, ProductInput } from '../../services/preventive-api';
import { range, shift } from '../agenda/calendar-range';

@Component({
  imports: [DatePipe, FormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule],
  templateUrl: './preventive.html',
  styleUrl: './preventive.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Preventive {
  private readonly api=inject(PreventiveApi);
  private readonly petsApi=inject(PetApi);
  private readonly auth=inject(AuthService);
  private readonly destroy=inject(DestroyRef);
  private readonly changes=inject(ChangeDetectorRef);
  private readonly route=inject(ActivatedRoute);
  catalog?: PreventiveCatalog;
  products: PreventiveProduct[]=[];
  applications: PreventiveApplication[]=[];
  reminders: PreventiveDue[]=[];
  events: PreventiveDue[]=[];
  pets: readonly PetSummary[]=[];
  readonly labels={ VACUNA: 'Vacuna', DESPARASITACION: 'Desparasitación' };
  readonly statusLabels={ OVERDUE: 'Vencida', TODAY: 'Hoy', UPCOMING: 'Próxima' };
  busy=false;
  error='';
  notice='';
  query='';
  leadDays=7;
  reportPet=this.route.snapshot.queryParamMap.get('mascota') ?? '';
  reportTitle='';
  month='';
  calendarDays: string[]=[];
  application={
    consultationId: this.route.snapshot.queryParamMap.get('consulta') ?? '', productId: '', lotId: '',
    appliedLocal: '', dose: null as number | null, unit: '', route: '', nextDate: '', notes: '', followsId: '',stockQuantity:'',
  };
  newProduct: ProductInput={ sku: '', name: '', kind: 'VACUNA', manufacturer: '', unit: '', lotControlled: true };
  newLot={ productId: '', code: '', expiresAt: '' };

  constructor() {
    this.loadCatalog();
    this.route.queryParamMap.pipe(skip(1),takeUntilDestroyed(this.destroy)).subscribe(params => {
      this.application.consultationId=params.get('consulta') ?? '';
      this.reportPet=params.get('mascota') ?? '';
      this.applications=[];
      this.reportTitle='';
      if (this.canRead() && this.reportPet) this.loadReport();
      this.changes.markForCheck();
    });
  }

  canRead() { return this.has('PREVENTIVE_READ'); }
  canWrite() { return this.has('PREVENTIVE_WRITE'); }
  canConfigure() { return this.has('PREVENTIVE_CONFIG'); }
  hasReportPet() { return this.pets.some(pet => pet.id===this.reportPet); }
  requiresLot() {
    const product=this.products.find(product => product.id===this.application.productId);
    return product?.kind==='VACUNA' || product?.lotControlled===true;
  }
  lots() { return this.catalog?.lots.filter(lot => lot.productId===this.application.productId) ?? []; }
  productChanged(): void {
    this.application.lotId='';
    this.application.stockQuantity='';
    this.application.unit=this.products.find(product => product.id===this.application.productId)?.unit ?? '';
  }
  ownLot() { return this.catalog?.lots.find(lot=>lot.id===this.application.lotId)?.origin==='PROPIO'; }
  stockUnit() { return this.products.find(product=>product.id===this.application.productId)?.unit??''; }

  findPets(): void {
    this.petsApi.list(this.query.trim(),'ALL',0,'').pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: result => { this.pets=result.items; this.changes.markForCheck(); },
      error: failure => { this.error=failure.message; this.changes.markForCheck(); },
    });
  }

  loadReport(): void {
    if (!this.reportPet || this.busy) return;
    this.applications=[];
    this.reportTitle='';
    const pet=this.reportPet;
    this.run(this.api.history(pet),data => {
      if (this.reportPet!==pet) return;
      this.applications=[...data.vaccines.map(row => row.application),...data.dewormings.map(row => row.application)]
        .sort((left,right) => right.appliedAt.localeCompare(left.appliedAt));
      this.reportTitle=this.applications[0]?.pet ?? ('Paciente #' + pet);
    });
  }

  loadCalendar(): void {
    if (!/^\d{4}-\d{2}$/.test(this.month)) return;
    const month=this.month;
    const dates=range(month+'-01','month');
    this.calendarDays=dates.days;
    this.api.calendar(dates.from,dates.until).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: data => { if (this.month===month) this.events=data.items; this.changes.markForCheck(); },
      error: failure => { this.error=failure.message; this.changes.markForCheck(); },
    });
  }

  moveMonth(direction: number): void {
    this.month=shift(this.month+'-01','month',direction).slice(0,7);
    this.loadCalendar();
  }

  onDay(day: string) { return this.events.filter(event => event.dueDate===day); }

  loadReminders(): void {
    if (!Number.isInteger(this.leadDays) || this.leadDays<0 || this.leadDays>365) return;
    this.api.reminders(this.leadDays).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: data => { this.reminders=data.items; this.changes.markForCheck(); },
      error: failure => { this.error=failure.message; this.changes.markForCheck(); },
    });
  }

  apply(form: NgForm): void {
    if (form.invalid || this.application.dose===null) return;
    const date=new Date(this.application.appliedLocal);
    if (!Number.isFinite(date.getTime()) || date.getTime()>Date.now()) {
      this.error='Indica una fecha de aplicación válida que no sea futura.';
      return;
    }
    const value=this.application;
    this.run(this.api.apply({
      consultationId:value.consultationId,productId:value.productId,lotId:value.lotId || null,
      appliedAt:date.toISOString(),dose:value.dose!,unit:value.unit,route:value.route,
      nextDate:value.nextDate || null,notes:value.notes,followsId:value.followsId || null,
      stockQuantity:this.ownLot()?value.stockQuantity||null:null,
    }),() => {
      this.notice='Aplicación registrada.';
      this.application={ ...this.application,lotId:'',appliedLocal:'',dose:null,route:'',nextDate:'',notes:'',followsId:'',stockQuantity:'' };
      this.loadReminders();
      this.loadCalendar();
      if (this.reportPet) this.refreshReport();
    });
  }

  follow(event: PreventiveDue): void {
    this.reportPet=event.petId;
    this.loadReport();
    this.application.followsId=event.id;
    this.application.productId=event.productId;
    this.productChanged();
    this.application.consultationId='';
    document.getElementById('register-preventive')?.scrollIntoView({ behavior:'smooth' });
  }

  createProduct(form: NgForm): void {
    if (form.invalid) return;
    this.run(this.api.product(this.newProduct),() => { this.notice='Producto agregado.'; this.loadCatalog(); });
  }

  createLot(form: NgForm): void {
    if (form.invalid) return;
    this.run(this.api.lot(this.newLot.productId,this.newLot.code,this.newLot.expiresAt),
      () => { this.notice='Lote agregado.'; this.loadCatalog(); });
  }

  printReport(): void { window.print(); }

  private refreshReport(): void {
    const pet=this.reportPet;
    this.api.history(pet).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: data => {
        if (this.reportPet===pet) {
          this.applications=[...data.vaccines.map(row => row.application),...data.dewormings.map(row => row.application)]
            .sort((left,right) => right.appliedAt.localeCompare(left.appliedAt));
          this.reportTitle=this.applications[0]?.pet ?? ('Paciente #' + pet);
        }
        this.changes.markForCheck();
      },
      error: failure => { this.error=failure.message; this.changes.markForCheck(); },
    });
  }

  private loadCatalog(): void {
    this.api.catalog().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: data => {
        this.catalog=data;
        this.products=[...data.vaccines.map(row => row.product),...data.dewormingProducts.map(row => row.product)];
        if (!this.month) this.month=data.today.slice(0,7);
        if (this.canRead()) {
          this.loadReminders();
          this.loadCalendar();
          if (this.reportPet) this.refreshReport();
        }
        this.changes.markForCheck();
      },
      error: failure => { this.error=failure.message; this.changes.markForCheck(); },
    });
  }

  private has(permission: string) { return this.auth.user()?.permissions.includes(permission) ?? false; }

  private run<T>(request: Observable<T>,done: (data:T)=>void): void {
    if (this.busy) return;
    this.busy=true;
    this.error='';
    this.notice='';
    request.pipe(takeUntilDestroyed(this.destroy),finalize(() => { this.busy=false; this.changes.markForCheck(); }))
      .subscribe({next:done,error:failure => { this.error=failure.message; }});
  }
}
