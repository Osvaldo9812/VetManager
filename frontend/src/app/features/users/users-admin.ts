import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { EMPTY, Observable, catchError, finalize, forkJoin, of, switchMap, tap } from 'rxjs';
import { ApiFailure } from '../../models/api';
import { CatalogEntry, ManagedRole, ManagedUser } from '../../models/rbac';
import { AuthService } from '../../services/auth-service';
import { RbacService } from '../../services/rbac-service';
import { StatusLabel } from '../../shared/status-label';

@Component({
  imports: [ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule,
    MatSelectModule, StatusLabel],
  templateUrl: './users-admin.html',
  styleUrl: './users-admin.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class UsersAdmin {
  private readonly api = inject(RbacService);
  private readonly auth = inject(AuthService);
  private readonly forms = inject(NonNullableFormBuilder);
  readonly users = signal<readonly ManagedUser[]>([]);
  readonly roles = signal<readonly ManagedRole[]>([]);
  readonly permissions = signal<readonly CatalogEntry[]>([]);
  readonly busy = signal(false);
  readonly message = signal('');
  readonly error = signal('');
  readonly page = signal(0);
  readonly hasNext = signal(false);
  readonly account = signal<ManagedUser | 'new' | null>(null);
  readonly assignment = signal<{ kind: 'roles' | 'permissions'; id: string; ids: readonly string[] } | null>(null);
  readonly catalog = signal<{ kind: 'roles' | 'permissions'; entry?: CatalogEntry } | null>(null);
  readonly confirmation = signal<{ kind: 'status'; user: ManagedUser }
    | { kind: 'roles' | 'permissions'; entry: CatalogEntry } | null>(null);
  readonly accountForm = this.forms.group({
    login: ['', [Validators.required, Validators.maxLength(80)]],
    name: ['', [Validators.required, Validators.maxLength(255)]],
    password: ['', [Validators.minLength(12), Validators.maxLength(72)]],
  });
  readonly code = this.forms.control('', [Validators.required, Validators.pattern('[A-Z][A-Z0-9_]{1,79}')]);

  constructor() {
    this.load();
  }

  can(permission: string): boolean {
    return this.auth.user()?.permissions.includes(permission) ?? false;
  }

  canManage(user: ManagedUser): boolean {
    const admin = this.roles().find(role => role.code === 'ADMIN');
    return !admin || !user.roleIds.includes(admin.id) || this.canManageAdmin();
  }

  canManageAdmin(): boolean {
    return this.auth.user()?.roles.includes('ADMIN') ?? false;
  }

  roleNames(user: ManagedUser): string {
    if (!user.roleIds.length) return 'Sin roles';
    return user.roleIds.map(id => this.roles().find(role => role.id === id)?.code ?? '#' + id).join(', ');
  }

  goTo(page: number): void {
    this.page.set(page);
    this.load();
  }

  editAccount(user: ManagedUser | 'new'): void {
    this.cancel();
    this.account.set(user);
    this.accountForm.reset(user === 'new' ? { login: '', name: '', password: '' }
      : { login: user.login, name: user.name, password: '' });
  }

  saveAccount(): void {
    const account = this.account();
    if (!account || this.accountForm.invalid || this.busy()) return;
    const { login, name, password } = this.accountForm.getRawValue();
    if (account === 'new' && !password) {
      this.error.set('Escribe una contraseña inicial de al menos 12 caracteres.');
      return;
    }
    this.accountForm.controls.password.reset();
    this.mutate(this.api.saveUser({ login: login.trim(), name: name.trim(), password: password || undefined },
      account === 'new' ? undefined : account.id));
  }

  editAssignment(kind: 'roles' | 'permissions', id: string, ids: readonly string[]): void {
    this.cancel();
    this.assignment.set({ kind, id, ids });
  }

  choose(ids: readonly string[]): void {
    this.assignment.update(current => current && { ...current, ids });
  }

  saveAssignment(): void {
    const current = this.assignment();
    if (!current || this.busy()) return;
    this.mutate(current.kind === 'roles' ? this.api.assignRoles(current.id, current.ids)
      : this.api.assignPermissions(current.id, current.ids));
  }

  editCatalog(kind: 'roles' | 'permissions', entry?: CatalogEntry): void {
    this.cancel();
    this.catalog.set({ kind, entry });
    this.code.reset(entry?.code ?? '');
  }

  saveCatalog(): void {
    const current = this.catalog();
    if (!current || this.code.invalid || this.busy()) return;
    this.mutate(this.api.saveEntry(current.kind, this.code.value, current.entry?.id));
  }

  confirm(): void {
    const selected = this.confirmation();
    if (!selected || this.busy()) return;
    this.mutate(selected.kind === 'status'
      ? this.api.setActive(selected.user.id, !selected.user.active)
      : this.api.deleteEntry(selected.kind, selected.entry.id));
  }

  cancel(): void {
    this.account.set(null);
    this.catalog.set(null);
    this.assignment.set(null);
    this.confirmation.set(null);
    this.accountForm.controls.password.reset();
    this.error.set('');
    this.message.set('');
  }

  private load(): void {
    this.busy.set(true);
    this.fetch().pipe(finalize(() => this.busy.set(false))).subscribe({
      error: (failure: ApiFailure) => this.error.set(failure.message || 'No se pudo cargar la administración.'),
    });
  }

  private fetch() {
    return forkJoin({
      users: this.can('USERS_READ') ? this.api.users(this.page()) : of({ items: [], hasNext: false }),
      roles: this.can('ROLES_READ') ? this.api.roles() : of([]),
      permissions: this.can('PERMISSIONS_READ') ? this.api.permissions() : of([]),
    }).pipe(tap(result => {
      this.users.set(result.users.items);
      this.hasNext.set(result.users.hasNext);
      this.roles.set(result.roles);
      this.permissions.set(result.permissions);
    }));
  }

  private mutate(operation: Observable<unknown>): void {
    this.error.set('');
    this.message.set('');
    this.busy.set(true);
    operation.pipe(
      switchMap(() => {
        this.cancel();
        this.message.set('Cambio guardado.');
        return this.auth.syncIdentity().pipe(switchMap(() => this.fetch()));
      }),
      catchError((failure: ApiFailure) => {
        this.error.set(failure.message || 'No se pudo completar la operación.');
        return EMPTY;
      }),
      finalize(() => this.busy.set(false)),
    ).subscribe();
  }
}
