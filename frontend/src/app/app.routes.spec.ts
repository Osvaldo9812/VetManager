import {NotificationStore} from './core/notification-store';
import {BranchApi} from './services/branch-api';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from './app.routes';
import { AuthService } from './services/auth-service';
import { AgendaApi } from './services/agenda-api';
import { MedicalApi } from './services/medical-api';
import { ConsultationApi } from './services/consultation-api';
import { PreventiveApi } from './services/preventive-api';
import { PrescriptionApi } from './services/prescription-api';
import { HospitalizationApi } from './services/hospitalization-api';
import { SurgeryApi } from './services/surgery-api';
import { LaboratoryApi } from './services/laboratory-api';
import { PetApi } from './services/pet-api';
import { of } from 'rxjs';
import { signal } from '@angular/core';

describe('Rutas del frontend', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [
      provideRouter(routes, withComponentInputBinding()),
      {provide:NotificationStore,useValue:{count:signal(null),refresh:()=>{},clear:()=>{}}},
      {provide:BranchApi,useValue:{context:()=>of({branches:[{id:'1',name:'Clínica original',active:true}],currentId:'1'})}},
      { provide: AuthService, useValue: {
        ensureSession: () => of(true),
        user: signal(null),
        syncIdentity: () => of({ id: '1', name: 'Cuenta', roles: [], permissions: ['AGENDA_READ'] }),
      } },
      { provide: AgendaApi, useValue: {
        upcoming: () => of({ zone: 'America/Mexico_City', today: '2026-11-04', appointments: [] }),
        calendar: () => of({ zone: 'America/Mexico_City', today: '2026-11-04', appointments: [] }),
        vets: () => of([]), owners: () => of([]),
      } },
    ] });
  });

  it('muestra el calendario de agenda', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/agenda');
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Agenda');
  });

  it('redirige un expediente cuando falta sesión', async () => {
    TestBed.overrideProvider(AuthService, { useValue: { ensureSession: () => of(false), user: signal(null) } });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/mascotas/42/expediente');
    expect(TestBed.inject(Router).url).toContain('/login');
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Iniciar sesión');
  });

  it('restringe el expediente con sesión y sin permiso clínico', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/mascotas/42/expediente');
    expect(TestBed.inject(Router).url).toBe('/acceso-restringido');
  });

  it('muestra la línea de tiempo al veterinario autorizado', async () => {
    const identity = { permissions: ['MEDICAL_READ'] };
    TestBed.overrideProvider(AuthService, { useValue: {
      ensureSession: () => of(true), user: signal(identity), syncIdentity: () => of(identity),
    } });
    TestBed.configureTestingModule({ providers: [{ provide: MedicalApi, useValue: {
      get: () => of({ patient: 'Luna', archived: false, history: [], attachments: [], timeline: [
        { type: 'WEIGHT', occurredAt: '2025-02-01T12:00:00Z', title: '5.250 kg', author: 'Profesional' },
      ] }),
    } }] });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/mascotas/42/expediente');
    expect(harness.routeNativeElement?.textContent).toContain('Peso · 5.250 kg');
    expect(harness.routeNativeElement?.textContent).not.toContain('Nuevo registro');
  });

  it('bloquea el acceso directo a usuarios sin permisos de lectura RBAC', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/usuarios');
    expect(TestBed.inject(Router).url).toBe('/acceso-restringido');
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Acceso restringido');
  });

  it('muestra un borrador asignado al auxiliar sin controles de cierre', async () => {
    const identity = { permissions: ['CONSULTATION_MEASURE'] };
    TestBed.overrideProvider(AuthService, { useValue: {
      ensureSession: () => of(true), user: signal(identity), syncIdentity: () => of(identity),
    } });
    const summary = { id: '1', petId: '42', pet: 'Luna', veterinarian: 'Veterinaria', reason: 'Revisión',
      openedAt: '2026-11-04T12:00:00Z', closedAt: null };
    TestBed.configureTestingModule({ providers: [{ provide: ConsultationApi, useValue: {
      history: () => of([summary]),
      catalog: () => of({ veterinarians: [], diagnoses: [], vitals: [] }),
      get: () => of({ summary, editable: true, measurementsOnly: true, diagnoses: [], amendments: [], version: 0 }),
    } }] });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/consultas');
    const element = harness.routeNativeElement!;
    const button = [...element.querySelectorAll('button')].find(item => item.textContent?.includes('Luna'));
    button?.click();
    harness.detectChanges();
    expect(element.textContent).toContain('Signos vitales');
    expect(element.textContent).not.toContain('Finalizar borrador guardado');
    expect(element.textContent).not.toContain('Plan y tratamiento');
  });

  it('bloquea la ficha de propietario sin permiso de lectura', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/propietarios/42');
    expect(TestBed.inject(Router).url).toBe('/acceso-restringido');
  });

  it('permite configurar productos sin exponer historial clínico', async () => {
    const identity={ permissions:['PREVENTIVE_CONFIG'] };
    TestBed.overrideProvider(AuthService,{ useValue:{
      ensureSession:()=>of(true),user:signal(identity),syncIdentity:()=>of(identity),
    } });
    TestBed.configureTestingModule({ providers:[
      { provide:PetApi,useValue:{} },
      { provide:PreventiveApi,useValue:{
        catalog:()=>of({ vaccines:[],dewormingProducts:[],lots:[],consultations:[],
          zone:'America/Mexico_City',today:'2026-11-05' }),
      } },
    ] });
    const harness=await RouterTestingHarness.create();
    await harness.navigateByUrl('/prevencion');
    expect(harness.routeNativeElement?.textContent).toContain('Agregar producto al catálogo');
    expect(harness.routeNativeElement?.textContent).not.toContain('Reporte preventivo por mascota');
  });

  it('inicia la receta con dosis y pauta vacías para captura profesional', async () => {
    const identity={permissions:['PRESCRIPTION_READ','PRESCRIPTION_WRITE']};
    TestBed.overrideProvider(AuthService,{useValue:{
      ensureSession:()=>of(true),user:signal(identity),syncIdentity:()=>of(identity),
    }});
    TestBed.configureTestingModule({providers:[{provide:PrescriptionApi,useValue:{
      context:()=>of({settings:{clinic:{name:'Clínica ficticia',address:'Dirección',contact:'Contacto'},version:0},
        profile:{name:'Profesional',registration:'DEMO'},consultations:[{id:'1',pet:'Luna',veterinarian:'Profesional'}]}),
      history:()=>of([]),
    }}]});
    const harness=await RouterTestingHarness.create();
    await harness.navigateByUrl('/recetas');
    const element=harness.routeNativeElement!;
    [...element.querySelectorAll('button')].find(button=>button.textContent?.includes('Crear receta'))?.click();
    harness.detectChanges();
    await harness.fixture.whenStable();
    expect(element.querySelector<HTMLInputElement>('input[name=dose0]')?.value).toBe('');
    expect(element.querySelector<HTMLInputElement>('input[name=frequency0]')?.value).toBe('');
    expect(element.querySelector<HTMLInputElement>('input[name=duration0]')?.value).toBe('');
    expect(element.querySelector<HTMLInputElement>('input[name=dose0]')?.required).toBe(true);
  });

  it('permite configurar la clínica sin abrir historial de recetas', async () => {
    const identity={permissions:['PRESCRIPTION_CONFIG']};
    TestBed.overrideProvider(AuthService,{useValue:{
      ensureSession:()=>of(true),user:signal(identity),syncIdentity:()=>of(identity),
    }});
    TestBed.configureTestingModule({providers:[{provide:PrescriptionApi,useValue:{
      context:()=>of({settings:{clinic:null,version:-1},profile:null,consultations:[]}),
    }}]});
    const harness=await RouterTestingHarness.create();
    await harness.navigateByUrl('/recetas');
    expect(harness.routeNativeElement?.textContent).toContain('Datos de la clínica para recetas');
    expect(harness.routeNativeElement?.textContent).not.toContain('Recetas anteriores');
  });

  it('muestra cuidados al auxiliar asignado y reserva el alta al veterinario', async () => {
    const identity={permissions:['HOSPITALIZATION_READ','HOSPITALIZATION_CARE']};
    TestBed.overrideProvider(AuthService,{useValue:{
      ensureSession:()=>of(true),user:signal(identity),syncIdentity:()=>of(identity),
    }});
    const patient={id:'1',consultationId:'1',petId:'42',patient:'Luna',veterinarian:'Profesional',
      reason:'Observación',admittedAt:'2026-11-05T12:00:00Z',dischargedAt:null,kennelId:'1',kennel:'J-01'};
    TestBed.configureTestingModule({providers:[{provide:HospitalizationApi,useValue:{
      context:()=>of({kennels:[{id:'1',code:'J-01',description:'Jaula',active:true,occupied:true}],
        consultations:[],zone:'America/Mexico_City',today:'2026-11-05'}),
      history:()=>of([patient]),
      get:()=>of({patient,canManage:false,canCare:true,stays:[],monitoring:[],feeding:[],medication:[],orders:[],discharge:null}),
    }}]});
    const harness=await RouterTestingHarness.create();
    await harness.navigateByUrl('/hospitalizacion');
    const element=harness.routeNativeElement!;
    [...element.querySelectorAll('button')].find(button=>button.textContent?.includes('Abrir hospitalización'))?.click();
    harness.detectChanges();
    await harness.fixture.whenStable();
    expect(element.textContent).toContain('Signos vitales y evolución médica');
    expect(element.querySelector('input[name=condition]')).toBeNull();
    expect(element.querySelector<HTMLInputElement>('input[name=dose]')?.value).toBe('');
    expect(element.querySelector<HTMLInputElement>('input[name=monitorTime]')?.value).not.toBe('');
  });

  it('permite configurar jaulas sin exponer pacientes al administrador', async () => {
    const identity={permissions:['HOSPITALIZATION_CONFIG']};
    TestBed.overrideProvider(AuthService,{useValue:{
      ensureSession:()=>of(true),user:signal(identity),syncIdentity:()=>of(identity),
    }});
    TestBed.configureTestingModule({providers:[{provide:HospitalizationApi,useValue:{
      context:()=>of({kennels:[],consultations:[],zone:'America/Mexico_City',today:'2026-11-05'}),
    }}]});
    const harness=await RouterTestingHarness.create();
    await harness.navigateByUrl('/hospitalizacion');
    expect(harness.routeNativeElement?.textContent).toContain('Registrar jaula');
    expect(harness.routeNativeElement?.textContent).not.toContain('Panel de pacientes e historial');
  });

  it('impide completar desde la interfaz cuando falta el reporte quirúrgico', async () => {
    const identity={permissions:['SURGERY_READ','SURGERY_WRITE','SURGERY_CARE']};
    TestBed.overrideProvider(AuthService,{useValue:{
      ensureSession:()=>of(true),user:signal(identity),syncIdentity:()=>of(identity),
    }});
    const surgery={id:'1',consultationId:'1',petId:'42',patient:'Luna',veterinarian:'Profesional',procedure:'Procedimiento ficticio',
      schedule:{startsAt:'2026-11-05T12:00:00Z',endsAt:'2026-11-05T13:00:00Z'},state:'IN_PROGRESS',
      startedAt:'2026-11-05T12:00:00Z',endedAt:null,version:1,patientActive:true};
    TestBed.configureTestingModule({providers:[{provide:SurgeryApi,useValue:{
      context:()=>of({consultations:[],staff:[],zone:'America/Mexico_City',today:'2026-11-05'}),
      history:()=>of([surgery]),
      get:()=>of({surgery,canManage:true,canDocument:true,canCare:true,canAttach:true,
        team:[],events:[],attachments:[],consents:[]}),
    }}]});
    const harness=await RouterTestingHarness.create();
    await harness.navigateByUrl('/cirugias');
    const element=harness.routeNativeElement!;
    [...element.querySelectorAll('button')].find(button=>button.textContent?.includes('Abrir cirugía'))?.click();
    harness.detectChanges();
    const complete=[...element.querySelectorAll('button')].find(button=>button.textContent?.includes('Completar cirugía'));
    expect(complete?.disabled).toBe(true);
    expect(element.querySelector('textarea[name=performed]')).not.toBeNull();
  });

  it('muestra seguimiento posoperatorio al auxiliar sin acciones del cirujano', async () => {
    const identity={permissions:['SURGERY_READ','SURGERY_CARE']};
    TestBed.overrideProvider(AuthService,{useValue:{
      ensureSession:()=>of(true),user:signal(identity),syncIdentity:()=>of(identity),
    }});
    const surgery={id:'1',consultationId:'1',petId:'42',patient:'Luna',veterinarian:'Profesional',procedure:'Procedimiento ficticio',
      schedule:{startsAt:'2026-11-05T12:00:00Z',endsAt:'2026-11-05T13:00:00Z'},state:'COMPLETED',
      startedAt:'2026-11-05T12:00:00Z',endedAt:'2026-11-05T13:00:00Z',version:1,patientActive:true};
    TestBed.configureTestingModule({providers:[{provide:SurgeryApi,useValue:{
      context:()=>of({consultations:[],staff:[],zone:'America/Mexico_City',today:'2026-11-05'}),
      history:()=>of([surgery]),
      get:()=>of({surgery,canManage:false,canDocument:false,canCare:true,canAttach:true,
        team:[],events:[],attachments:[],consents:[]}),
    }}]});
    const harness=await RouterTestingHarness.create();
    await harness.navigateByUrl('/cirugias');
    const element=harness.routeNativeElement!;
    [...element.querySelectorAll('button')].find(button=>button.textContent?.includes('Abrir cirugía'))?.click();
    harness.detectChanges();
    expect(element.querySelector('textarea[name=evolution]')).not.toBeNull();
    expect(element.querySelector('textarea[name=protocol]')).toBeNull();
    expect(element.querySelector('textarea[name=performed]')).toBeNull();
  });

  it('permite configurar referencias de laboratorio sin exponer solicitudes clínicas', async () => {
    const identity={permissions:['LAB_CONFIG']};
    TestBed.overrideProvider(AuthService,{useValue:{
      ensureSession:()=>of(true),user:signal(identity),syncIdentity:()=>of(identity),
    }});
    TestBed.configureTestingModule({providers:[{provide:LaboratoryApi,useValue:{
      context:()=>of({studies:[],tests:[],laboratories:[],methods:[],sampleTypes:[],species:[],references:[],staff:[],consultations:[]}),
    }}]});
    const harness=await RouterTestingHarness.create();
    await harness.navigateByUrl('/laboratorio');
    expect(harness.routeNativeElement?.textContent).toContain('Referencias configurables');
    expect(harness.routeNativeElement?.textContent).not.toContain('Solicitudes e historial de estudios');
  });

  it('mantiene vacíos los valores del resultado y reserva la revisión al veterinario', async () => {
    const identity={permissions:['LAB_READ','LAB_PROCESS']};
    TestBed.overrideProvider(AuthService,{useValue:{
      ensureSession:()=>of(true),user:signal(identity),syncIdentity:()=>of(identity),
    }});
    const order={id:'1',consultationId:'1',petId:'42',patient:'Luna',studyId:'1',methodId:'1',laboratoryId:'1',
      study:'Estudio ficticio',method:'Método',laboratory:'Laboratorio',assignedTo:'Personal de laboratorio',
      reason:'Solicitud ficticia',state:'PROCESSING',version:1,requestedAt:'2026-11-05T12:00:00Z',
      speciesId:'1',sampleTypeId:'1',patientActive:true};
    TestBed.configureTestingModule({providers:[{provide:LaboratoryApi,useValue:{
      context:()=>of({studies:[],tests:[{id:'1',studyId:'1',code:'P1',name:'Prueba'}],
        laboratories:[],methods:[],sampleTypes:[],species:[],references:[],staff:[],consultations:[]}),
      history:()=>of([order]),
      get:()=>of({order,canProcess:true,canCancel:true,canReview:false,canAttach:true,
        tests:[{id:'1',studyId:'1',code:'P1',name:'Prueba'}],samples:[],results:[],documents:[],events:[]}),
    }}]});
    const harness=await RouterTestingHarness.create();
    await harness.navigateByUrl('/laboratorio');
    const element=harness.routeNativeElement!;
    [...element.querySelectorAll('button')].find(button=>button.textContent?.includes('Abrir solicitud'))?.click();
    harness.detectChanges();
    await harness.fixture.whenStable();
    expect(element.querySelector<HTMLInputElement>('input[name=value_1]')?.value).toBe('');
    expect(element.querySelector('select[name=reviewDecision]')).toBeNull();
    expect(element.textContent).toContain('Sin referencia configurada para esta combinación.');
  });

  it('muestra el calendario preventivo y exige lote al elegir una vacuna', async () => {
    const identity={ permissions:['PREVENTIVE_READ','PREVENTIVE_WRITE'] };
    TestBed.overrideProvider(AuthService,{ useValue:{
      ensureSession:()=>of(true),user:signal(identity),syncIdentity:()=>of(identity),
    } });
    TestBed.configureTestingModule({ providers:[
      { provide:PetApi,useValue:{} },
      { provide:PreventiveApi,useValue:{
        catalog:()=>of({ vaccines:[{product:{ id:'1',name:'Producto ficticio',kind:'VACUNA',unit:'unidad',
          manufacturer:'Prueba',lotControlled:true }}],dewormingProducts:[],lots:[],
          consultations:[{id:'1',pet:'Luna',veterinarian:'Profesional'}],zone:'America/Mexico_City',today:'2026-11-05' }),
        reminders:()=>of({items:[]}),
        calendar:()=>of({items:[]}),
      } },
    ] });
    const harness=await RouterTestingHarness.create();
    await harness.navigateByUrl('/prevencion');
    const element=harness.routeNativeElement!;
    expect(element.querySelectorAll('.calendar .day').length).toBe(42);
    const product=element.querySelector<HTMLSelectElement>('select[name=productId]')!;
    product.value='1';
    product.dispatchEvent(new Event('change',{bubbles:true}));
    harness.detectChanges();
    expect(element.querySelector<HTMLSelectElement>('select[name=lotId]')?.required).toBe(true);
    expect(element.querySelector<HTMLInputElement>('input[name=nextDate]')?.value).toBe('');
  });
});
