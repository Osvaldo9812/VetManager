import {DestroyRef} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {timer} from 'rxjs';
import {NotificationStore} from '../core/notification-store';
import {FormsModule} from '@angular/forms';
import {Router} from '@angular/router';
import {BranchApi,Branch} from '../services/branch-api';
import {BranchSelection} from '../core/branch-selection';
import { BreakpointObserver } from '@angular/cdk/layout';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { map } from 'rxjs';
import { AppErrorHandler } from '../core/app-error-handler';
import { navigationGroups } from './navigation';
import { NotificationCenter } from './notification-center';
import { AuthService } from '../services/auth-service';
import { RBAC_READ } from '../models/rbac';
import { consultationPermissions } from '../guards/consultation-guard';
import { preventivePermissions } from '../guards/preventive-guard';
import { prescriptionPermissions } from '../guards/prescription-guard';
import { hospitalizationPermissions } from '../guards/hospitalization-guard';

@Component({
  imports: [FormsModule,MatButtonModule, MatMenuModule, MatSidenavModule, MatToolbarModule, MatTooltipModule,
    RouterLink, RouterLinkActive, RouterOutlet],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Shell {
  readonly branchSelection=inject(BranchSelection);branches=signal<Branch[]>([]);branchError=signal(false);
  private readonly router=inject(Router);
  constructor(){if(this.auth.user()?.permissions.includes('NOTIFICATIONS_READ'))timer(0,30000).pipe(takeUntilDestroyed(this.destroy)).subscribe(()=>this.notifications.refresh());inject(BranchApi).context().subscribe({next:context=>{this.branches.set(context.branches);if(!context.branches.some(b=>b.id===this.branchSelection.id()))this.branchSelection.set(context.currentId??'');},error:()=>this.branchError.set(true)});}
  changeBranch(id:string){this.notifications.clear();this.branchSelection.set(id);if(this.auth.user()?.permissions.includes('NOTIFICATIONS_READ'))this.notifications.refresh();void this.router.navigate(['/inicio']);}

  private readonly breakpoints = inject(BreakpointObserver);
  private readonly dialog = inject(MatDialog);
  private readonly auth = inject(AuthService);
  readonly mobile = this.matches('(max-width: 767.98px)');
  readonly tablet = this.matches('(min-width: 768px) and (max-width: 1199.98px)');
  readonly desktopCollapsed = signal(false);
  readonly mobileOpened = signal(false);
  readonly compact = computed(() => !this.mobile() && (this.tablet() || this.desktopCollapsed()));
  readonly notifications=inject(NotificationStore);
  readonly notificationCount=this.notifications.count;
  private readonly destroy=inject(DestroyRef);
  readonly hasUnexpectedError = inject(AppErrorHandler).hasUnexpectedError;
  readonly user = this.auth.user;
  readonly groups = computed(() => navigationGroups.map(group => ({
    ...group,
    items: [...group.items].filter(item => {
      const permissions = this.user()?.permissions ?? [];
      if(item.path==='notificaciones')return permissions.includes('NOTIFICATIONS_READ');
      if(item.path==='reportes')return permissions.some(p=>p.startsWith('REPORT_')&&p!=='REPORT_EXPORT');
      if (item.path === 'usuarios') return RBAC_READ.some(permission => permissions.includes(permission));
      if (item.path === 'mascotas') return permissions.includes('PETS_READ') || permissions.includes('PETS_READ_ASSIGNED');
      if (item.path === 'agenda') return permissions.includes('AGENDA_READ') || permissions.includes('AGENDA_CONFIG');
        if (item.path === 'consultas') return consultationPermissions.some(permission => permissions.includes(permission));
        if (item.path === 'prevencion') return preventivePermissions.some(permission => permissions.includes(permission));
        if (item.path === 'recetas') return prescriptionPermissions.some(permission => permissions.includes(permission));
        if (item.path === 'hospitalizacion') return hospitalizationPermissions.some(permission => permissions.includes(permission));
        if (item.path === 'cirugias') return permissions.includes('SURGERY_READ');
        if (item.path === 'laboratorio') return permissions.includes('LAB_READ')||permissions.includes('LAB_CONFIG');
        if (item.path === 'facturacion') return permissions.includes('BILLING_READ');
        if (item.path === 'ventas') return permissions.includes('SALE_READ');
        if (item.path === 'caja') return permissions.includes('CASH_READ');
        if (item.path === 'compras') return permissions.includes('PURCHASE_READ');
        if (item.path === 'inventario') return permissions.includes('INVENTORY_READ');
      return item.path !== 'propietarios' || permissions.includes('OWNERS_READ');
    }),
  })));
  readonly signingOut = signal(false);
  readonly logoutError = signal(false);

  logout(): void {
    this.logoutError.set(false);
    this.signingOut.set(true);
    this.auth.logout().subscribe({
      error: () => {
        this.signingOut.set(false);
        this.logoutError.set(true);
      },
    });
  }

  openNotifications(): void {
    this.dialog.open(NotificationCenter, { width: '440px', maxWidth: 'calc(100vw - 32px)' });
  }

  private matches(query: string) {
    return toSignal(this.breakpoints.observe(query).pipe(map(result => result.matches)), {
      initialValue: this.breakpoints.isMatched(query),
    });
  }
}
