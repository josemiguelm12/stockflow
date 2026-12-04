import { Component, inject, signal } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { AuthService } from '../../core/auth/auth.service';
import { PASSWORD_HINT, matching, passwordPolicy } from '../../core/auth/password.validators';
import { errorMessage } from '../../core/services/api-error';
import { AUTH_IMPORTS } from './auth-imports';
import { takeFragmentToken } from './fragment-token';

@Component({
  selector: 'app-reset-password',
  imports: [...AUTH_IMPORTS],
  template: `
    <app-auth-card title="Nueva contraseña">
      @if (done()) {
        <p class="alert ok" role="status">Contraseña restablecida. Ya puede iniciar sesión.</p>
      } @else if (!token) {
        <p class="alert warn">Falta el enlace de recuperación. Ábralo desde el correo o solicite otro.</p>
      } @else {
        <form [formGroup]="form" (ngSubmit)="submit()">
          <mat-form-field class="full">
            <mat-label>Nueva contraseña</mat-label>
            <input matInput type="password" formControlName="password" autocomplete="new-password" data-testid="password" />
            <mat-hint>{{ hint }}</mat-hint>
            <mat-error>{{ hint }}</mat-error>
          </mat-form-field>
          <mat-form-field class="full">
            <mat-label>Repita la contraseña</mat-label>
            <input matInput type="password" formControlName="confirm" autocomplete="new-password" data-testid="confirm" />
          </mat-form-field>
          @if (form.hasError('mismatch') && form.controls.confirm.touched) {
            <p class="alert error">Las contraseñas no coinciden.</p>
          }
          @if (error()) {
            <p class="alert error" role="alert">{{ error() }}</p>
          }
          <button mat-flat-button class="full" type="submit" [disabled]="busy()">Restablecer</button>
        </form>
      }
      <p class="links"><a routerLink="/login">Ir a iniciar sesión</a><a routerLink="/forgot-password">Solicitar otro enlace</a></p>
    </app-auth-card>
  `,
})
export class ResetPasswordPage {
  private readonly auth = inject(AuthService);
  readonly token = takeFragmentToken('/reset-password');
  readonly hint = PASSWORD_HINT;
  readonly busy = signal(false);
  readonly done = signal(false);
  readonly error = signal('');
  readonly form = inject(FormBuilder).nonNullable.group(
    { password: ['', [Validators.required, passwordPolicy]], confirm: ['', Validators.required] },
    { validators: matching('password', 'confirm') },
  );

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.auth.resetPassword(this.token, this.form.getRawValue().password).subscribe({
      next: () => {
        this.auth.clear();
        this.done.set(true);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(error, { 400: 'El enlace no es válido o venció, o la contraseña no cumple la política.' }));
      },
    });
  }
}
