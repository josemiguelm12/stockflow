import { Component, inject, signal } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { PageEvent } from '@angular/material/paginator';
import { AuditEntityType, AuditEntry, Page } from '../../core/models/api.models';
import { errorMessage } from '../../core/services/api-error';
import { AuditService } from '../../core/services/audit.service';
import { rangeError, toQueryRange } from '../../core/services/dates';
import { UsersService } from '../../core/services/users.service';
import { PAGE_IMPORTS } from '../page-imports';
import { AuditDetail, AuditDetailData } from './audit-detail';

export const ACTIONS: Record<string, string> = {
  PERMISSION_REQUEST_APPROVED: 'Aprobación de permiso',
  PERMISSION_REQUEST_REJECTED: 'Rechazo de permiso',
  DOCUMENT_UPLOADED: 'Documento subido',
  DOCUMENT_DELETED: 'Documento eliminado',
  USER_ROLE_CHANGED: 'Cambio de rol',
  USER_DEACTIVATED: 'Usuario desactivado',
  USER_REACTIVATED: 'Usuario reactivado',
  PASSWORD_RESET_COMPLETED_BY_SELF: 'Contraseña restablecida por el usuario',
  PASSWORD_RESET_FORCED_BY_ADMIN: 'Restablecimiento forzado',
};

export const ENTITIES: Record<AuditEntityType, string> = { PERMISSION_REQUEST: 'Solicitud de permiso', DOCUMENT: 'Documento', USER: 'Usuario' };

const UUID = /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/;

@Component({
  selector: 'app-audit',
  imports: [...PAGE_IMPORTS],
  template: `
    <app-page-header title="Auditoría" subtitle="Historial inmutable de acciones sensibles (solo consulta)" />
    <mat-card class="pad">
      <form class="filters" [formGroup]="form" (ngSubmit)="search()">
        <mat-form-field class="grow" subscriptSizing="dynamic"><mat-label>Usuario (UUID del actor)</mat-label><input matInput formControlName="userId" data-testid="audit-user" /><mat-error>Debe ser un UUID.</mat-error></mat-form-field>
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>Entidad</mat-label>
          <mat-select formControlName="entityType">
            <mat-option value="">Todas</mat-option>
            <mat-option value="PERMISSION_REQUEST">Solicitud de permiso</mat-option>
            <mat-option value="DOCUMENT">Documento</mat-option>
            <mat-option value="USER">Usuario</mat-option>
          </mat-select>
        </mat-form-field>
        <mat-form-field subscriptSizing="dynamic"><mat-label>Desde</mat-label><input matInput type="date" formControlName="from" /></mat-form-field>
        <mat-form-field subscriptSizing="dynamic"><mat-label>Hasta (incluido)</mat-label><input matInput type="date" formControlName="to" /></mat-form-field>
        <button mat-flat-button type="submit" data-testid="audit-search">Filtrar</button>
      </form>
      @if (error()) {
        <p class="alert error" role="alert">{{ error() }}</p>
      }
    </mat-card>
    <mat-card>
      @if (loading()) {
        <mat-progress-bar mode="indeterminate" />
      }
      @if (data()?.items?.length) {
        <div class="table-wrap">
          <table class="data">
            <thead><tr><th>Fecha y hora</th><th>Actor</th><th>Acción</th><th>Entidad</th><th>Identificador</th><th></th></tr></thead>
            <tbody>
              @for (entry of data()?.items; track entry.id) {
                <tr>
                  <td>{{ entry.occurredAt | date: 'medium' }}</td>
                  <td><small>{{ actor(entry.userId) }}</small></td>
                  <td>{{ actionLabel(entry.action) }}</td>
                  <td>{{ entities[entry.entityType] }}</td>
                  <td><small>{{ entry.entityId }}</small></td>
                  <td><button mat-stroked-button (click)="open(entry)" data-testid="audit-open">Detalle</button></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      } @else if (!loading()) {
        <app-empty-state message="No hay registros para esos filtros." icon="history" />
      }
      <mat-paginator [length]="data()?.totalElements ?? 0" [pageIndex]="page" [pageSize]="size" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
    </mat-card>
  `,
})
export class AuditPage {
  private readonly service = inject(AuditService);
  private readonly dialog = inject(MatDialog);
  readonly entities = ENTITIES;
  readonly data = signal<Page<AuditEntry> | null>(null);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly emails = signal(new Map<string, string>());
  readonly form = inject(FormBuilder).nonNullable.group({ userId: ['', Validators.pattern(UUID)], entityType: '' as AuditEntityType | '', from: '', to: '' });
  page = 0;
  size = 20;

  constructor() {
    // Ayuda de lectura: nombres de los primeros 100 usuarios; el resto se muestra por identificador.
    inject(UsersService).list(0, 100).subscribe({ next: (p) => this.emails.set(new Map(p.items.map((u) => [u.id, u.email]))), error: () => undefined });
    this.load();
  }

  actor(id: string): string {
    return this.emails().get(id) ?? id;
  }

  actionLabel(action: string): string {
    return ACTIONS[action] ?? action;
  }

  search(): void {
    this.page = 0;
    this.load();
  }

  onPage(event: PageEvent): void {
    this.page = event.pageIndex;
    this.size = event.pageSize;
    this.load();
  }

  load(): void {
    const { userId, entityType, from, to } = this.form.getRawValue();
    const invalid = rangeError(from, to);
    this.error.set(invalid ?? '');
    if (invalid || this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading.set(true);
    this.service.list({ page: this.page, size: this.size, userId, entityType, ...toQueryRange(from, to) }).subscribe({
      next: (p) => {
        this.data.set(p);
        this.loading.set(false);
      },
      error: (e: unknown) => {
        this.loading.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }

  open(entry: AuditEntry): void {
    this.dialog.open<AuditDetail, AuditDetailData>(AuditDetail, {
      data: { entry, actor: this.actor(entry.userId), action: this.actionLabel(entry.action) },
      width: '720px',
      maxWidth: '95vw',
    });
  }
}
