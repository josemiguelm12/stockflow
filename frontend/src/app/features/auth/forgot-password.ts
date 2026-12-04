import { Component, inject, signal } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { AuthService } from '../../core/auth/auth.service';
import { errorMessage } from '../../core/services/api-error';
import { AUTH_IMPORTS } from './auth-imports';

@Component({
  selector: 'app-forgot-password',
  imports: [...AUTH_IMPORTS],
  template: `
    <app-auth-card title="Recuperar contraseña">
      @if (done()) {
        <p class="alert ok" role="status">Si la cuenta es elegible, recibirá un correo para restablecer la contraseña.</p>
      } @else {
        <form [formGroup]="form" (ngSubmit)="submit()">
          <mat-form-field class="full">
            <mat-label>Correo electrónico</mat-label>
            <input matInput type="email" formControlName="email" data-testid="email" />
            <mat-error>Escriba un correo válido.</mat-error>
          </mat-form-field>
          @if (error()) {
            <p class="alert error" role="alert">{{ error() }}</p>
          }
          <button mat-flat-button class="full" type="submit" [disabled]="busy()">Enviar enlace</button>
        </form>
      }
      <p class="links"><a routerLink="/login">Volver a iniciar sesión</a></p>
    </app-auth-card>
  `,
})
export class ForgotPasswordPage {
  private readonly auth = inject(AuthService);
  readonly busy = signal(false);
  readonly done = signal(false);
  readonly error = signal('');
  readonly form = inject(FormBuilder).nonNullable.group({ email: ['', [Validators.required, Validators.email]] });

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.auth.forgotPassword(this.form.getRawValue().email).subscribe({
      next: () => this.done.set(true),
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(error));
      },
    });
  }
}
