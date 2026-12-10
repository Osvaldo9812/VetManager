import {notificationGuard} from './guards/notification-guard';
import {reportGuard} from './guards/report-guard';
import { billingGuard } from './guards/billing-guard';
import { posGuard } from './guards/pos-guard';
import { purchaseGuard } from './guards/purchase-guard';
import { Route, Routes } from '@angular/router';
import { sessionGuard } from './guards/session-guard';
import { rbacGuard } from './guards/rbac-guard';
import { ownerGuard } from './guards/owner-guard';
import { petGuard } from './guards/pet-guard';
import { agendaGuard } from './guards/agenda-guard';
import { medicalGuard } from './guards/medical-guard';
import { consultationGuard } from './guards/consultation-guard';
import { preventiveGuard } from './guards/preventive-guard';
import { prescriptionGuard } from './guards/prescription-guard';
import { hospitalizationGuard } from './guards/hospitalization-guard';
import { surgeryGuard } from './guards/surgery-guard';
import { laboratoryGuard } from './guards/laboratory-guard';
import { inventoryGuard } from './guards/inventory-guard';
import { navigationGroups } from './layout/navigation';
import { Shell } from './layout/shell';

const loadPlaceholder = () => import('./features/placeholder/placeholder').then(m => m.Placeholder);
const previewRoutes: Routes = navigationGroups.flatMap(group =>
  [...group.items].filter(item => !['notificaciones', 'reportes', 'inicio', 'usuarios', 'propietarios', 'mascotas', 'agenda', 'consultas', 'prevencion', 'recetas', 'hospitalizacion', 'cirugias', 'laboratorio', 'inventario', 'compras', 'ventas', 'caja', 'facturacion'].includes(item.path)).map((item): Route => ({
    path: item.path,
    title: `${item.label} · VetManager`,
    loadComponent: loadPlaceholder,
    data: { title: item.label, message: 'Esta sección se habilitará en una fase posterior.' },
  })),
);

export const routes: Routes = [{
  path: 'login',
  title: 'Iniciar sesión · VetManager',
  loadComponent: () => import('./features/login/login').then(m => m.Login),
}, {
  path: '',
  component: Shell,
  canActivate: [sessionGuard],
  canActivateChild: [sessionGuard],
  children: [
    { path: '', pathMatch: 'full', redirectTo: 'inicio' },
    {
      path: 'inicio',
      title: 'Inicio · VetManager',
      loadComponent: () => import('./features/dashboard/dashboard').then(m => m.Dashboard),
    },
    {
      path: 'mascotas',
      children: [
        { path: '', pathMatch: 'full', title: 'Mascotas · VetManager', canActivate: [petGuard],
          loadComponent: () => import('./features/pets/pet-list').then(m => m.PetList) },
        { path: 'nueva', title: 'Registrar mascota · VetManager', canActivate: [petGuard], data: { write: true },
          loadComponent: () => import('./features/pets/pet-form').then(m => m.PetForm) },
        { path: ':id/editar', title: 'Editar mascota · VetManager', canActivate: [petGuard], data: { write: true },
          loadComponent: () => import('./features/pets/pet-form').then(m => m.PetForm) },
        { path: ':id/expediente', title: 'Expediente clínico · VetManager', canActivate: [medicalGuard],
          loadComponent: () => import('./features/medical/medical-record').then(m => m.MedicalRecordPage) },
        { path: ':id', title: 'Paciente · VetManager', canActivate: [petGuard],
          loadComponent: () => import('./features/pets/pet-detail').then(m => m.PetDetail) },
      ],
    },
    ...previewRoutes,
    {path:'notificaciones',title:'Notificaciones · VetManager',canActivate:[notificationGuard],loadComponent:()=>import('./features/notifications/notifications').then(m=>m.NotificationsPage)},
    {path:'reportes',title:'Reportes · VetManager',canActivate:[reportGuard],loadComponent:()=>import('./features/reports/reports').then(m=>m.ReportsPage)},
    { path: 'facturacion', title: 'Facturación · VetManager', canActivate: [billingGuard],
      loadComponent: () => import('./features/billing/billing').then(m => m.BillingPage) },
    { path: 'ventas', title: 'Punto de venta · VetManager', canActivate: [posGuard],
      loadComponent: () => import('./features/sales/sales').then(m => m.SalesPage) },
    { path: 'caja', title: 'Caja · VetManager', canActivate: [posGuard], data: { cash: true },
      loadComponent: () => import('./features/cash/cash').then(m => m.CashPage) },
    { path: 'compras', title: 'Compras · VetManager', canActivate: [purchaseGuard],
      loadComponent: () => import('./features/purchases/purchases').then(m => m.PurchasesPage) },
    { path: 'inventario', title: 'Inventario · VetManager', canActivate: [inventoryGuard],
      loadComponent: () => import('./features/inventory/inventory').then(m => m.InventoryPage) },
    { path: 'laboratorio', title: 'Laboratorio · VetManager', canActivate: [laboratoryGuard],
      loadComponent: () => import('./features/laboratory/laboratory').then(m => m.LaboratoryPage) },
    { path: 'cirugias', title: 'Cirugías · VetManager', canActivate: [surgeryGuard],
      loadComponent: () => import('./features/surgery/surgery').then(m => m.SurgeryPage) },
    { path: 'hospitalizacion', title: 'Hospitalización · VetManager', canActivate: [hospitalizationGuard],
      loadComponent: () => import('./features/hospitalization/hospitalization').then(m => m.HospitalizationPage) },
    { path: 'recetas', title: 'Recetas · VetManager', canActivate: [prescriptionGuard],
      loadComponent: () => import('./features/prescriptions/prescriptions').then(m => m.Prescriptions) },
    { path: 'prevencion', title: 'Prevención · VetManager', canActivate: [preventiveGuard],
      loadComponent: () => import('./features/preventive/preventive').then(m => m.Preventive) },
    { path: 'consultas', title: 'Consultas · VetManager', canActivate: [consultationGuard],
      loadComponent: () => import('./features/consultations/consultations').then(m => m.Consultations) },
    { path: 'agenda', pathMatch: 'full', title: 'Agenda · VetManager', canActivate: [agendaGuard],
      loadComponent: () => import('./features/agenda/agenda').then(m => m.Agenda) },
    { path: 'agenda/configuracion', title: 'Horarios · VetManager', canActivate: [agendaGuard], data: { settings: true },
      loadComponent: () => import('./features/agenda/agenda-settings').then(m => m.AgendaSettings) },
    {
      path: 'propietarios',
      children: [
        { path: '', pathMatch: 'full', title: 'Propietarios · VetManager', canActivate: [ownerGuard],
          loadComponent: () => import('./features/owners/owner-list').then(m => m.OwnerList) },
        { path: 'nuevo', title: 'Registrar propietario · VetManager', canActivate: [ownerGuard], data: { write: true },
          loadComponent: () => import('./features/owners/owner-form').then(m => m.OwnerForm) },
        { path: ':id/editar', title: 'Editar propietario · VetManager', canActivate: [ownerGuard], data: { write: true },
          loadComponent: () => import('./features/owners/owner-form').then(m => m.OwnerForm) },
        { path: ':id', title: 'Detalle de propietario · VetManager', canActivate: [ownerGuard],
          loadComponent: () => import('./features/owners/owner-detail').then(m => m.OwnerDetail) },
      ],
    },
    {
      path: 'usuarios',
      title: 'Usuarios y permisos · VetManager',
      canActivate: [rbacGuard],
      loadComponent: () => import('./features/users/users-admin').then(m => m.UsersAdmin),
    },
    {
      path: 'acceso-restringido', title: 'Acceso restringido · VetManager', loadComponent: loadPlaceholder,
      data: { title: 'Acceso restringido', message: 'Tu cuenta no tiene acceso a este destino.' },
    },
    {
      path: '**', title: 'Página no encontrada · VetManager', loadComponent: loadPlaceholder,
      data: { title: 'Página no encontrada', message: 'Comprueba la dirección o regresa al inicio.' },
    },
  ],
}];
