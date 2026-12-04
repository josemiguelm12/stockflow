import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { switchMap } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { OrderAction, OrderStatus, PurchaseOrder } from '../../core/models/api.models';
import { errorMessage } from '../../core/services/api-error';
import { OrdersService } from '../../core/services/orders.service';
import { UiService } from '../../core/services/ui.service';
import { STATUS_LABELS } from '../../shared/components/ui';
import { PAGE_IMPORTS } from '../page-imports';
import { ACTION_LABELS, ALL_ACTIONS, TERMINAL, availableActions } from './order-rules';

const CONFLICT = 'Transición no permitida para el estado actual, o falta el proveedor.';

@Component({
  selector: 'app-order-detail',
  imports: [...PAGE_IMPORTS],
  template: `
    <app-page-header title="Detalle de orden" [subtitle]="id()">
      <a mat-stroked-button routerLink="/purchase-orders"><mat-icon>arrow_back</mat-icon>Volver</a>
    </app-page-header>
    @if (loading()) {
      <mat-progress-bar mode="indeterminate" />
    }
    @if (loadError()) {
      <p class="alert error" role="alert">{{ loadError() }}</p>
    }
    @if (order(); as o) {
      <mat-card class="pad">
        <ol class="steps">
          @for (step of flow; track step) {
            <li [class.current]="o.status === step">{{ labels[step] }}</li>
          }
          @if (o.status === 'CANCELLED') {
            <li class="current">Cancelada</li>
          }
        </ol>
        <dl class="details">
          <dt>Estado</dt><dd data-testid="order-status"><app-status [value]="o.status" /> @if (terminal()) {<small class="muted">(terminal)</small>}</dd>
          <dt>Proveedor</dt><dd>{{ o.supplierId ?? 'Sin proveedor' }}</dd>
          <dt>Propietario</dt><dd>{{ o.ownerId === null ? 'Sin propietario (histórica)' : o.ownerId === auth.user()?.id ? 'Usted' : o.ownerId }}</dd>
          <dt>Creada</dt><dd>{{ o.createdAt | date: 'medium' }}</dd>
          <dt>Enviada</dt><dd>{{ o.submittedAt ? (o.submittedAt | date: 'medium') : '—' }}</dd>
          <dt>Aprobada</dt><dd>{{ o.approvedAt ? (o.approvedAt | date: 'medium') : '—' }}</dd>
        </dl>
        <div class="row-actions">
          @for (action of actions(); track action) {
            <button mat-flat-button [class.danger]="action === 'cancel'" (click)="run(action)" [attr.data-testid]="'action-' + action">{{ actionLabels[action] }}</button>
          } @empty {
            <span class="muted">No hay operaciones disponibles para su rol en este estado.</span>
          }
        </div>
        <p class="muted">El sistema no dispone de edición de órdenes ni de líneas de detalle: solo creación y transiciones de estado.</p>
      </mat-card>

      <mat-card class="pad">
        <h2>Verificación de reglas del servidor</h2>
        <p class="muted">Envía cualquier operación, aunque no corresponda, para comprobar que el backend la rechaza. Si es válida, se ejecutará de verdad.</p>
        <div class="row-actions">
          @for (action of allActions; track action) {
            <button mat-stroked-button (click)="run(action)" [attr.data-testid]="'probe-' + action">Intentar: {{ actionLabels[action] }}</button>
          }
        </div>
        @if (result()) {
          <p class="alert" [class.ok]="resultOk()" [class.error]="!resultOk()" role="status" data-testid="probe-result">{{ result() }}</p>
        }
      </mat-card>
    }
  `,
})
export class OrderDetailPage {
  readonly id = input.required<string>();
  readonly auth = inject(AuthService);
  private readonly orders = inject(OrdersService);
  private readonly ui = inject(UiService);
  readonly order = signal<PurchaseOrder | null>(null);
  readonly loading = signal(false);
  readonly loadError = signal('');
  readonly result = signal('');
  readonly resultOk = signal(false);
  readonly flow: OrderStatus[] = ['DRAFT', 'SUBMITTED', 'APPROVED', 'RECEIVED'];
  readonly labels = STATUS_LABELS;
  readonly actionLabels = ACTION_LABELS;
  readonly allActions = ALL_ACTIONS;
  readonly terminal = computed(() => TERMINAL.includes(this.order()?.status ?? 'DRAFT'));
  readonly actions = computed(() => {
    const order = this.order();
    return order ? availableActions(order, this.auth.user()?.id ?? '', this.auth.isAdmin()) : [];
  });

  constructor() {
    effect(() => this.load(this.id()));
  }

  load(id: string): void {
    this.loading.set(true);
    this.orders.get(id).subscribe({
      next: (order) => {
        this.order.set(order);
        this.loadError.set('');
        this.loading.set(false);
      },
      error: (e: unknown) => {
        this.order.set(null);
        this.loadError.set(errorMessage(e, { 403: 'Esta orden no le pertenece.' }));
        this.loading.set(false);
      },
    });
  }

  run(action: OrderAction): void {
    const label = ACTION_LABELS[action];
    this.ui
      .confirm({ title: label, message: '¿Confirma la operación sobre esta orden?', action: 'Confirmar' })
      .pipe(switchMap(() => this.orders.transition(this.id(), action)))
      .subscribe({
        next: () => {
          this.report(true, `${label}: operación realizada.`);
          this.ui.success('Operación realizada.');
          this.load(this.id());
        },
        error: (e: unknown) => {
          this.report(false, `${label}: ${errorMessage(e, { 409: CONFLICT })}`);
          this.ui.error(e, { 409: CONFLICT });
          this.load(this.id());
        },
      });
  }

  private report(ok: boolean, text: string): void {
    this.resultOk.set(ok);
    this.result.set(text);
  }
}
