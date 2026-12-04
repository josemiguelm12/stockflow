import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, input, signal } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { errorMessage } from '../../core/services/api-error';
import { AUTH_IMPORTS } from './auth-imports';

@Component({
  selector: 'app-login',
  imports: [...AUTH_IMPORTS],
  template: `
    <app-auth-card title="Iniciar sesión">
      @if (reason() === 'expired') {
        <p class="alert warn" role="alert">Su sesión expiró o dejó de ser válida. Inicie sesión de nuevo.</p>
      }
      @if (reason() === 'password') {
        <p class="alert ok" role="status">Contraseña actualizada. Inicie sesión con la nueva contraseña.</p>
      }
      <form [formGroup]="form" (ngSubmit)="submit()">
        <mat-form-field class="full">
          <mat-label>Correo electrónico</mat-label>
          <input matInput type="email" formControlName="email" autocomplete="username" data-testid="email" />
          <mat-error>Escriba un correo válido.</mat-error>
        </mat-form-field>
        <mat-form-field class="full">
          <mat-label>Contraseña</mat-label>
          <input matInput type="password" formControlName="password" autocomplete="current-password" data-testid="password" />
          <mat-error>Escriba su contraseña.</mat-error>
        </mat-form-field>
        @if (error()) {
          <p class="alert error" role="alert">{{ error() }}</p>
        }
        @if (busy()) {
          <mat-progress-bar mode="indeterminate" />
        }
        <button mat-flat-button class="full" type="submit" [disabled]="busy()">Entrar</button>
      </form>
      <p class="links">
        <a routerLink="/register">Crear una cuenta</a>
        <a routerLink="/forgot-password">¿Olvidó su contraseña?</a>
        <a routerLink="/activate">Activar cuenta</a>
      </p>
    </app-auth-card>
  `,
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  readonly reason = input<string>();
  readonly returnUrl = input<string>();
  readonly busy = signal(false);
  readonly error = signal('');
  readonly form = inject(FormBuilder).nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set('');
    const { email, password } = this.form.getRawValue();
    this.auth.login(email, password).subscribe({
      next: () => void this.router.navigateByUrl(safeReturnUrl(this.returnUrl())),
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(loginError(error));
      },
    });
  }
}

/** Solo rutas internas: evita redirecciones abiertas. */
export function safeReturnUrl(url: string | undefined): string {
  return url && url.startsWith('/') && !url.startsWith('//') ? url : '/dashboard';
}

export function loginError(error: unknown): string {
  if (error instanceof HttpErrorResponse && error.status === 403) {
    const title = (error.error as { title?: string } | null)?.title;
    return title === 'Password reset required'
      ? 'Un administrador exige restablecer su contraseña. Use «¿Olvidó su contraseña?» o el enlace recibido por correo.'
      : 'La cuenta no está activa. Actívela con el enlace recibido por correo.';
  }
  return errorMessage(error, { 401: 'Correo o contraseña incorrectos, o cuenta bloqueada temporalmente.' });
}
