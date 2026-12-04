import { Component, computed, inject, signal } from '@angular/core';
import { ChartConfiguration } from 'chart.js';
import { forkJoin } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { OrderStatus } from '../../core/models/api.models';
import { errorMessage } from '../../core/services/api-error';
import { DocumentsService } from '../../core/services/documents.service';
import { NotificationsService } from '../../core/services/notifications.service';
import { OrdersService } from '../../core/services/orders.service';
import { PermissionsService } from '../../core/services/permissions.service';
import { UsersService } from '../../core/services/users.service';
import { ChartView } from '../../shared/components/chart';
import { STATUS_LABELS } from '../../shared/components/ui';
import { PAGE_IMPORTS } from '../page-imports';

const STATES: OrderStatus[] = ['DRAFT', 'SUBMITTED', 'APPROVED', 'RECEIVED', 'CANCELLED'];
interface Metric { label: string; value: number | string; icon: string; link: string; }

@Component({
  selector: 'app-dashboard',
  imports: [...PAGE_IMPORTS, ChartView],
  template: `
    <app-page-header title="Panel" [subtitle]="auth.isAdmin() ? 'Resumen global' : 'Resumen de su actividad'" />
    @if (loading()) {
      <mat-progress-bar mode="indeterminate" />
    }
    @if (error()) {
      <p class="alert error" role="alert">{{ error() }}</p>
    }
    <div class="metrics">
      @for (metric of metrics(); track metric.label) {
        <a class="metric card" [routerLink]="metric.link"><mat-icon>{{ metric.icon }}</mat-icon><span>{{ metric.label }}</span><strong>{{ metric.value }}</strong></a>
      }
    </div>
    <mat-card class="pad">
      <h2>Órdenes por estado</h2>
      @if (orderTotal() > 0) {
        <app-chart [config]="chart()" label="Órdenes por estado" />
      } @else if (!loading()) {
        <app-empty-state message="Todavía no hay órdenes." icon="shopping_cart" />
      }
    </mat-card>
  `,
})
export class DashboardPage {
  readonly auth = inject(AuthService);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly metrics = signal<Metric[]>([]);
  readonly counts = signal<number[]>([0, 0, 0, 0, 0]);
  readonly orderTotal = computed(() => this.counts().reduce((a, b) => a + b, 0));
  readonly chart = computed<ChartConfiguration>(() => ({
    type: 'bar',
    data: { labels: STATES.map((s) => STATUS_LABELS[s] ?? s), datasets: [{ label: 'Órdenes', backgroundColor: '#2563eb', data: this.counts() }] },
    options: { responsive: true, maintainAspectRatio: false, plugins: { legend: { display: false } }, scales: { y: { beginAtZero: true, ticks: { precision: 0 } } } },
  }));

  private readonly users = inject(UsersService);

  constructor() {
    const orders = inject(OrdersService);
    const permissions = inject(PermissionsService);
    forkJoin({
      states: forkJoin(STATES.map((s) => orders.list(0, 1, s))),
      unread: inject(NotificationsService).list(0, 1, false),
      documents: inject(DocumentsService).list(),
      pending: permissions.pending(),
      granted: permissions.hasOrderPermission(),
    }).subscribe({
      next: (r) => {
        const counts = r.states.map((p) => p.totalElements);
        this.counts.set(counts);
        this.metrics.set([
          { label: 'Órdenes de compra', value: counts.reduce((a, b) => a + b, 0), icon: 'shopping_cart', link: '/purchase-orders' },
          { label: 'Notificaciones sin leer', value: r.unread.totalElements, icon: 'notifications', link: '/notifications' },
          { label: 'Documentos', value: r.documents.length, icon: 'description', link: '/documents' },
          { label: this.auth.isAdmin() ? 'Solicitudes pendientes' : 'Mis solicitudes pendientes', value: r.pending.length, icon: 'pending_actions', link: '/permissions' },
          { label: 'Permiso para crear órdenes', value: r.granted ? 'Concedido' : 'No concedido', icon: 'verified_user', link: '/permissions' },
        ]);
        this.loading.set(false);
        if (this.auth.isAdmin()) {
          this.addUsers();
        }
      },
      error: (e: unknown) => {
        this.loading.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }

  private addUsers(): void {
    this.users.list(0, 1).subscribe({
      next: (p) => this.metrics.update((m) => [...m, { label: 'Usuarios', value: p.totalElements, icon: 'group', link: '/users' }]),
      error: () => undefined,
    });
  }
}
