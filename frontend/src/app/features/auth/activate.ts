import { Component, inject, signal } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { AuthService } from '../../core/auth/auth.service';
import { errorMessage } from '../../core/services/api-error';
import { AUTH_IMPORTS } from './auth-imports';
import { takeFragmentToken } from './fragment-token';

@Component({
  selector: 'app-activate',
  imports: [...AUTH_IMPORTS],
  template: `
    <app-auth-card title="Activar cuenta">
      @if (activated()) {
        <p class="alert ok" role="status">Cuenta activada. Ya puede iniciar sesión.</p>
      } @else if (token) {
        <p>Confirme la activación de su cuenta.</p>
        <button mat-flat-button class="full" (click)="activate()" [disabled]="busy()">Activar cuenta</button>
      } @else {
        <p>Abra el enlace recibido por correo. Si venció, solicite uno nuevo.</p>
      }
      @if (message()) {
        <p class="alert ok" role="status">{{ message() }}</p>
      }
      @if (error()) {
        <p class="alert error" role="alert">{{ error() }}</p>
      }
      @if (!activated()) {
        <form [formGroup]="form" (ngSubmit)="resend()">
          <mat-form-field class="full">
            <mat-label>Correo para reenviar la activación</mat-label>
            <input matInput type="email" formControlName="email" />
            <mat-error>Escriba un correo válido.</mat-error>
          </mat-form-field>
          <button mat-stroked-button class="full" type="submit" [disabled]="busy()">Reenviar enlace</button>
        </form>
      }
      <p class="links"><a routerLink="/login">Ir a iniciar sesión</a></p>
    </app-auth-card>
  `,
})
export class ActivatePage {
  private readonly auth = inject(AuthService);
  readonly token = takeFragmentToken('/activate');
  readonly busy = signal(false);
  readonly activated = signal(false);
  readonly message = signal('');
  readonly error = signal('');
  readonly form = inject(FormBuilder).nonNullable.group({ email: ['', [Validators.required, Validators.email]] });

  activate(): void {
    this.busy.set(true);
    this.error.set('');
    this.auth.activate(this.token).subscribe({
      next: () => {
        this.busy.set(false);
        this.activated.set(true);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(error, { 400: 'El enlace no es válido, venció o ya fue usado.' }));
      },
    });
  }

  resend(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.auth.resendActivation(this.form.getRawValue().email).subscribe({
      next: () => {
        this.busy.set(false);
        this.message.set('Si la cuenta está pendiente de activación, recibirá un correo.');
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(error));
      },
    });
  }
}
