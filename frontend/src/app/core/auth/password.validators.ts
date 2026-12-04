import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** Réplica de la política del backend solo como ayuda: al menos 8 caracteres, una letra, un número y 72 bytes. */
export const passwordPolicy: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const value = String(control.value ?? '');
  if (!value) {
    return null;
  }
  const valid = value.length >= 8 && /\p{L}/u.test(value) && /\d/.test(value) && new TextEncoder().encode(value).length <= 72;
  return valid ? null : { passwordPolicy: true };
};

export function matching(first: string, second: string): ValidatorFn {
  return (group: AbstractControl): ValidationErrors | null =>
    group.get(first)?.value === group.get(second)?.value ? null : { mismatch: true };
}

export const PASSWORD_HINT = 'Mínimo 8 caracteres, con al menos una letra y un número.';
