import { Component, inject, signal } from '@angular/core';
import { PageEvent } from '@angular/material/paginator';
import { switchMap } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { Page, PendingPermissionRequest, PermissionRequest, PermissionStatus } from '../../core/models/api.models';
import { PermissionsService } from '../../core/services/permissions.service';
import { UiService } from '../../core/services/ui.service';
import { PAGE_IMPORTS } from '../page-imports';

@Component({
  selector: 'app-permissions',
  imports: [...PAGE_IMPORTS],
  template: `
    <app-page-header title="Gestión de permisos" subtitle="Permiso de negocio: crear órdenes de compra (PURCHASE_ORDER_CREATE)">
      <button mat-flat-button (click)="request()" data-testid="request-permission"><mat-icon>add</mat-icon>Solicitar permiso</button>
    </app-page-header>
    <p class="alert" [class.ok]="granted()" [class.warn]="!granted()" data-testid="permission-state">
      {{ granted() ? 'Usted tiene concedido el permiso para crear órdenes.' : 'Usted todavía no tiene el permiso para crear órdenes. Ningún rol lo sustituye.' }}
    </p>

    <mat-tab-group animationDuration="0ms">
      <mat-tab label="Mis solicitudes">
        <mat-card>
          @if (mine()?.items?.length) {
            <div class="table-wrap">
              <table class="data">
                <thead><tr><th>Solicitada</th><th>Estado</th><th>Decidida</th><th>Motivo de rechazo</th></tr></thead>
                <tbody>
                  @for (item of mine()?.items; track item.id) {
                    <tr>
                      <td>{{ item.requestedAt | date: 'medium' }}<small class="muted block">{{ item.id }}</small></td>
                      <td><app-status [value]="item.status" /></td>
                      <td>{{ item.decidedAt ? (item.decidedAt | date: 'medium') : '—' }}</td>
                      <td class="pre">{{ item.rejectionReason ?? '—' }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          } @else {
            <app-empty-state message="No ha enviado solicitudes." />
          }
          <mat-paginator [length]="mine()?.totalElements ?? 0" [pageIndex]="minePage" [pageSize]="size" (page)="onMine($event)" hidePageSize />
        </mat-card>
      </mat-tab>

      @if (auth.isAdmin()) {
        <mat-tab label="Pendientes de decisión">
          <mat-card>
            @if (pending().length) {
              <div class="table-wrap">
                <table class="data">
                  <thead><tr><th>Solicitante</th><th>Permiso</th><th>Solicitada</th><th>Decisión</th></tr></thead>
                  <tbody>
                    @for (item of pending(); track item.id) {
                      <tr>
                        <td><small>{{ item.requestedBy }}</small>@if (item.requestedBy === auth.user()?.id) {<strong class="block">(usted)</strong>}</td>
                        <td>{{ item.permissionCode }}</td>
                        <td>{{ item.requestedAt | date: 'medium' }}</td>
                        <td class="row-actions">
                          <button mat-flat-button (click)="approve(item)" data-testid="approve">Aprobar</button>
                          <button mat-stroked-button (click)="reject(item)" data-testid="reject">Rechazar</button>
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
              <p class="muted pad">El servidor rechaza resolver una solicitud propia o aprobar un permiso ya concedido.</p>
            } @else {
              <app-empty-state message="No hay solicitudes pendientes." />
            }
          </mat-card>
        </mat-tab>

        <mat-tab label="Historial completo">
          <mat-card>
            <div class="filters">
              <mat-form-field subscriptSizing="dynamic">
                <mat-label>Estado</mat-label>
                <mat-select [(ngModel)]="status" (selectionChange)="historyPage = 0; loadHistory()">
                  <mat-option value="">Todos</mat-option>
                  <mat-option value="PENDING">Pendiente</mat-option>
                  <mat-option value="APPLIED">Aplicada</mat-option>
                  <mat-option value="REJECTED">Rechazada</mat-option>
                </mat-select>
              </mat-form-field>
            </div>
            @if (history()?.items?.length) {
              <div class="table-wrap">
                <table class="data">
                  <thead><tr><th>Solicitante</th><th>Solicitada</th><th>Estado</th><th>Decidida por</th><th>Motivo</th></tr></thead>
                  <tbody>
                    @for (item of history()?.items; track item.id) {
                      <tr>
                        <td><small>{{ item.requestedBy }}</small></td>
                        <td>{{ item.requestedAt | date: 'medium' }}</td>
                        <td><app-status [value]="item.status" /></td>
                        <td><small>{{ item.decidedBy ?? '—' }}</small></td>
                        <td class="pre">{{ item.rejectionReason ?? '—' }}</td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            } @else {
              <app-empty-state message="No hay solicitudes con ese filtro." />
            }
            <mat-paginator [length]="history()?.totalElements ?? 0" [pageIndex]="historyPage" [pageSize]="size" (page)="onHistory($event)" hidePageSize />
          </mat-card>
        </mat-tab>
      }
    </mat-tab-group>
  `,
})
export class PermissionsPage {
  readonly auth = inject(AuthService);
  private readonly permissions = inject(PermissionsService);
  private readonly ui = inject(UiService);
  readonly mine = signal<Page<PermissionRequest> | null>(null);
  readonly history = signal<Page<PermissionRequest> | null>(null);
  readonly pending = signal<PendingPermissionRequest[]>([]);
  readonly granted = signal(false);
  readonly size = 10;
  minePage = 0;
  historyPage = 0;
  status: PermissionStatus | '' = '';

  constructor() {
    this.reload();
  }

  reload(): void {
    this.loadMine();
    this.permissions.hasOrderPermission().subscribe({ next: (value) => this.granted.set(value), error: (e: unknown) => this.ui.error(e) });
    if (this.auth.isAdmin()) {
      this.permissions.pending().subscribe({ next: (items) => this.pending.set(items), error: (e: unknown) => this.ui.error(e) });
      this.loadHistory();
    }
  }

  loadMine(): void {
    this.permissions.history({ page: this.minePage, size: this.size, mine: true }).subscribe({
      next: (page) => this.mine.set(page),
      error: (e: unknown) => this.ui.error(e),
    });
  }

  loadHistory(): void {
    this.permissions.history({ page: this.historyPage, size: this.size, status: this.status }).subscribe({
      next: (page) => this.history.set(page),
      error: (e: unknown) => this.ui.error(e),
    });
  }

  onMine(event: PageEvent): void {
    this.minePage = event.pageIndex;
    this.loadMine();
  }

  onHistory(event: PageEvent): void {
    this.historyPage = event.pageIndex;
    this.loadHistory();
  }

  request(): void {
    this.permissions.create().subscribe({
      next: () => {
        this.ui.success('Solicitud enviada. Un administrador distinto debe resolverla.');
        this.reload();
      },
      error: (e: unknown) => this.ui.error(e),
    });
  }

  approve(item: PendingPermissionRequest): void {
    this.ui
      .confirm({ title: 'Aprobar solicitud', message: 'El permiso se concederá de inmediato.', action: 'Aprobar' })
      .pipe(switchMap(() => this.permissions.approve(item.id)))
      .subscribe(this.outcome('Solicitud aprobada.'));
  }

  reject(item: PendingPermissionRequest): void {
    this.ui
      .confirm({ title: 'Rechazar solicitud', message: 'Indique el motivo; el solicitante lo recibirá.', action: 'Rechazar', textLabel: 'Motivo', maxLength: 1500 })
      .pipe(switchMap((reason) => this.permissions.reject(item.id, reason)))
      .subscribe(this.outcome('Solicitud rechazada.'));
  }

  private outcome(message: string) {
    return {
      next: () => {
        this.ui.success(message);
        this.reload();
      },
      error: (e: unknown) => {
        this.ui.error(e, { 409: 'No se puede resolver: es suya, ya fue resuelta o el usuario ya tiene el permiso.' });
        this.reload();
      },
    };
  }
}
