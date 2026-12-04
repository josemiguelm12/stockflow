import { Component, inject, signal } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { PASSWORD_HINT, matching, passwordPolicy } from '../../core/auth/password.validators';
import { errorMessage } from '../../core/services/api-error';
import { PermissionsService } from '../../core/services/permissions.service';
import { EmailPreference } from '../notifications/email-preference';
import { PAGE_IMPORTS } from '../page-imports';

@Component({
  selector: 'app-profile',
  imports: [...PAGE_IMPORTS, EmailPreference],
  template: `
    <app-page-header title="Mi perfil" />
    <mat-card class="pad">
      <dl class="details">
        <dt>Correo</dt><dd>{{ auth.user()?.email }}</dd>
        <dt>Rol</dt><dd><app-status [value]="auth.user()?.role ?? ''" /></dd>
        <dt>Identificador</dt><dd><small>{{ auth.user()?.id }}</small></dd>
        <dt>Permiso para crear órdenes</dt><dd>{{ granted() === null ? '…' : granted() ? 'Concedido' : 'No concedido' }}</dd>
      </dl>
    </mat-card>
    <app-email-preference />
    <mat-card class="pad narrow">
      <h2>Cambiar contraseña</h2>
      <p class="muted">Al cambiarla se cierran todas sus sesiones.</p>
      <form [formGroup]="form" (ngSubmit)="submit()">
        <mat-form-field class="full"><mat-label>Contraseña actual</mat-label><input matInput type="password" formControlName="current" autocomplete="current-password" /></mat-form-field>
        <mat-form-field class="full"><mat-label>Nueva contraseña</mat-label><input matInput type="password" formControlName="password" autocomplete="new-password" /><mat-hint>{{ hint }}</mat-hint><mat-error>{{ hint }}</mat-error></mat-form-field>
        <mat-form-field class="full"><mat-label>Repita la nueva contraseña</mat-label><input matInput type="password" formControlName="confirm" autocomplete="new-password" /></mat-form-field>
        @if (form.hasError('mismatch') && form.controls.confirm.touched) {
          <p class="alert error">Las contraseñas no coinciden.</p>
        }
        @if (error()) {
          <p class="alert error" role="alert">{{ error() }}</p>
        }
        <button mat-flat-button type="submit" [disabled]="busy()">Cambiar contraseña</button>
      </form>
    </mat-card>
  `,
})
export class ProfilePage {
  readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  readonly hint = PASSWORD_HINT;
  readonly granted = signal<boolean | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly form = inject(FormBuilder).nonNullable.group(
    { current: ['', Validators.required], password: ['', [Validators.required, passwordPolicy]], confirm: ['', Validators.required] },
    { validators: matching('password', 'confirm') },
  );

  constructor() {
    inject(PermissionsService).hasOrderPermission().subscribe({ next: (v) => this.granted.set(v), error: () => undefined });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set('');
    const { current, password } = this.form.getRawValue();
    this.auth.changePassword(current, password).subscribe({
      next: () => {
        this.auth.clear();
        void this.router.navigate(['/login'], { queryParams: { reason: 'password' } });
      },
      error: (e: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(e, { 400: 'La contraseña actual no es correcta o la nueva no cumple la política.' }));
      },
    });
  }
}
