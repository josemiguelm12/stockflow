import { Component, inject, signal } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { AuthService } from '../../core/auth/auth.service';
import { PASSWORD_HINT, matching, passwordPolicy } from '../../core/auth/password.validators';
import { errorMessage } from '../../core/services/api-error';
import { AUTH_IMPORTS } from './auth-imports';

@Component({
  selector: 'app-register',
  imports: [...AUTH_IMPORTS],
  template: `
    <app-auth-card title="Crear cuenta">
      @if (done()) {
        <p class="alert ok" role="status">Cuenta creada. Revise su correo y abra el enlace para activarla.</p>
      } @else {
        <form [formGroup]="form" (ngSubmit)="submit()">
          <mat-form-field class="full">
            <mat-label>Correo electrónico</mat-label>
            <input matInput type="email" formControlName="email" autocomplete="username" data-testid="email" />
            <mat-error>Escriba un correo válido.</mat-error>
          </mat-form-field>
          <mat-form-field class="full">
            <mat-label>Contraseña</mat-label>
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
          @if (busy()) {
            <mat-progress-bar mode="indeterminate" />
          }
          <button mat-flat-button class="full" type="submit" [disabled]="busy()">Registrarme</button>
        </form>
      }
      <p class="links"><a routerLink="/login">Volver a iniciar sesión</a><a routerLink="/activate">Reenviar activación</a></p>
    </app-auth-card>
  `,
})
export class RegisterPage {
  private readonly auth = inject(AuthService);
  readonly hint = PASSWORD_HINT;
  readonly busy = signal(false);
  readonly done = signal(false);
  readonly error = signal('');
  readonly form = inject(FormBuilder).nonNullable.group(
    { email: ['', [Validators.required, Validators.email]], password: ['', [Validators.required, passwordPolicy]], confirm: ['', Validators.required] },
    { validators: matching('password', 'confirm') },
  );

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set('');
    const { email, password } = this.form.getRawValue();
    this.auth.register(email, password).subscribe({
      next: () => this.done.set(true),
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(error, { 409: 'Ese correo ya está registrado.' }));
      },
    });
  }
}
