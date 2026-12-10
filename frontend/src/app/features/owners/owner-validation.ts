import { AbstractControl, ValidationErrors } from '@angular/forms';

export function ownerPhone(control: AbstractControl<string>): ValidationErrors | null {
  const phone = control.value.trim();
  const digits = phone.replace(/[^0-9]/g, '');
  return !phone || (/^\+?[0-9() .-]+$/.test(phone) && digits.length >= 7 && digits.length <= 15)
    ? null : { phone: true };
}

export function emergencyPair(control: AbstractControl): ValidationErrors | null {
  const name = Boolean(control.get('emergencyName')?.value.trim());
  const phone = Boolean(control.get('emergencyPhone')?.value.trim());
  return name === phone ? null : { emergencyPair: true };
}

export function nonBlank(control: AbstractControl<string>): ValidationErrors | null {
  return control.value.trim() ? null : { required: true };
}
