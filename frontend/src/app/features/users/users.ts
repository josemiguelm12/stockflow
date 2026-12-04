import { Component, inject, signal } from '@angular/core';
import { PageEvent } from '@angular/material/paginator';
import { Observable, switchMap } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { AdminUser, Page, Role } from '../../core/models/api.models';
import { UiService } from '../../core/services/ui.service';
import { UsersService } from '../../core/services/users.service';
import { PAGE_IMPORTS } from '../page-imports';

@Component({
  selector: 'app-users',
  imports: [...PAGE_IMPORTS],
  template: `
    <app-page-header title="Usuarios" subtitle="Administración de cuentas (solo administradores)" />
    @if (loading()) {
      <mat-progress-bar mode="indeterminate" />
    }
    <mat-card>
      @if (data()?.items?.length) {
        <div class="table-wrap">
          <table class="data">
            <thead><tr><th>Correo</th><th>Rol</th><th>Estado</th><th>Creada</th><th>Acciones</th></tr></thead>
            <tbody>
              @for (user of data()?.items; track user.id) {
                <tr>
                  <td>{{ user.email }}<small class="muted block">{{ user.id }}</small></td>
                  <td><app-status [value]="user.role" /></td>
                  <td>
                    <app-status [value]="user.accountStatus" />
                    @if (user.passwordResetRequired) {
                      <small class="muted block">Debe restablecer contraseña</small>
                    }
                  </td>
                  <td>{{ user.createdAt | date: 'short' }}</td>
                  <td class="row-actions">
                    <button mat-stroked-button (click)="toggleRole(user)" [disabled]="isSelf(user)">
                      {{ user.role === 'ADMIN' ? 'Hacer estándar' : 'Hacer administrador' }}
                    </button>
                    @if (user.accountStatus === 'ACTIVE') {
                      <button mat-stroked-button (click)="setStatus(user, 'DISABLED')" [disabled]="isSelf(user)">Desactivar</button>
                      <button mat-stroked-button (click)="forceReset(user)">Forzar nueva contraseña</button>
                    }
                    @if (user.accountStatus === 'DISABLED') {
                      <button mat-stroked-button (click)="setStatus(user, 'ACTIVE')">Reactivar</button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      } @else if (!loading()) {
        <app-empty-state message="No hay usuarios para mostrar." />
      }
      <mat-paginator [length]="data()?.totalElements ?? 0" [pageIndex]="page" [pageSize]="size" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
    </mat-card>
  `,
})
export class UsersPage {
  private readonly users = inject(UsersService);
  private readonly auth = inject(AuthService);
  private readonly ui = inject(UiService);
  readonly data = signal<Page<AdminUser> | null>(null);
  readonly loading = signal(false);
  page = 0;
  size = 20;

  constructor() {
    this.load();
  }

  isSelf(user: AdminUser): boolean {
    return user.id === this.auth.user()?.id;
  }

  onPage(event: PageEvent): void {
    this.page = event.pageIndex;
    this.size = event.pageSize;
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.users.list(this.page, this.size).subscribe({
      next: (page) => {
        this.data.set(page);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        this.ui.error(error);
      },
    });
  }

  toggleRole(user: AdminUser): void {
    const role: Role = user.role === 'ADMIN' ? 'STANDARD' : 'ADMIN';
    this.run('Cambiar rol', `¿Cambiar el rol de ${user.email}?`, () => this.users.changeRole(user.id, role), 'Rol actualizado.');
  }

  setStatus(user: AdminUser, status: 'ACTIVE' | 'DISABLED'): void {
    const title = status === 'ACTIVE' ? 'Reactivar cuenta' : 'Desactivar cuenta';
    this.run(title, `¿${title} de ${user.email}?`, () => this.users.changeStatus(user.id, status), 'Estado actualizado.');
  }

  forceReset(user: AdminUser): void {
    this.run('Forzar restablecimiento', `Se cerrarán las sesiones de ${user.email} y recibirá un correo.`,
      () => this.users.forcePasswordReset(user.id), 'Restablecimiento solicitado.');
  }

  private run(title: string, message: string, action: () => Observable<unknown>, success: string): void {
    this.ui.confirm({ title, message, action: 'Confirmar' }).pipe(switchMap(action)).subscribe({
      next: () => {
        this.ui.success(success);
        this.load();
      },
      error: (error: unknown) => {
        this.ui.error(error, { 409: 'El cambio no está permitido para esta cuenta.' });
        this.load();
      },
    });
  }
}
