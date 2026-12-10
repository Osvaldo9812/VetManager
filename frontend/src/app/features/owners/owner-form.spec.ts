import { TestBed } from '@angular/core/testing';
import { FormControl, FormGroup } from '@angular/forms';
import { ActivatedRoute, convertToParamMap, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { OwnerService } from '../../services/owner-service';
import { OwnerForm } from './owner-form';
import { emergencyPair, ownerPhone } from './owner-validation';

describe('Validación de propietarios', () => {
  it('acepta teléfonos formateados y rechaza números incompletos', () => {
    expect(ownerPhone(new FormControl('+52 (55) 1234-5678', { nonNullable: true }))).toBeNull();
    expect(ownerPhone(new FormControl('123', { nonNullable: true }))).toEqual({ phone: true });
  });

  it('requiere los dos campos de emergencia si se registra un contacto', () => {
    const form = new FormGroup({
      emergencyName: new FormControl('Contacto', { nonNullable: true }),
      emergencyPhone: new FormControl('', { nonNullable: true }),
    }, emergencyPair);
    expect(form.invalid).toBe(true);
    form.controls.emergencyPhone.setValue('5512345678');
    expect(form.valid).toBe(true);
  });

  it('solicita confirmación explícita antes de guardar una coincidencia', () => {
    const save = vi.fn()
      .mockReturnValueOnce(throwError(() => ({ code: 'POSIBLE_DUPLICADO', message: 'Coincidencia' })))
      .mockReturnValueOnce(of({ id: '7' }));
    const navigate = vi.fn().mockResolvedValue(true);
    TestBed.configureTestingModule({
      imports: [OwnerForm],
      providers: [
        { provide: OwnerService, useValue: { save } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({}) } } },
        { provide: Router, useValue: { navigate } },
      ],
    });
    const form = TestBed.createComponent(OwnerForm).componentInstance;
    form.form.patchValue({ firstName: 'Ana', lastName: 'Prueba', phone: '5512345678' });
    form.submit();
    expect(form.duplicate()).toBe(true);
    expect(save.mock.calls[0][0].confirmDuplicate).toBe(false);
    form.submit(true);
    expect(save.mock.calls[1][0].confirmDuplicate).toBe(true);
    expect(navigate).toHaveBeenCalledWith(['/propietarios', '7']);
  });
});
