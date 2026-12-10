import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AuthService } from '../../services/auth-service';
import { RbacService } from '../../services/rbac-service';
import { UsersAdmin } from './users-admin';

describe('Administración RBAC', () => {
  it('muestra el listado y oculta escrituras a una cuenta de solo lectura', async () => {
    const users = vi.fn(() => of({
      items: [{ id: '2', login: 'ejemplo', name: 'Cuenta de prueba', active: true, roleIds: [] }],
      hasNext: false,
    }));
    TestBed.configureTestingModule({
      imports: [UsersAdmin],
      providers: [
        { provide: AuthService, useValue: {
          user: signal({ id: '1', name: 'Lectura', roles: [], permissions: ['USERS_READ'] }),
        } },
        { provide: RbacService, useValue: { users } },
      ],
    });
    const fixture = TestBed.createComponent(UsersAdmin);
    fixture.detectChanges();
    await fixture.whenStable();
    const root: HTMLElement = fixture.nativeElement;
    expect(root.querySelector('table')?.textContent).toContain('Cuenta de prueba');
    expect(root.textContent).not.toContain('Crear usuario');
    expect(root.textContent).not.toContain('Asignar roles');
    expect(root.textContent).not.toContain('Desactivar');
    expect(root.textContent).not.toContain('Crear permiso');
    expect(users).toHaveBeenCalledOnce();
  });
});
