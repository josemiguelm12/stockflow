import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-page-header',
  template: `
    <div class="page-header">
      <div>
        <h1>{{ title() }}</h1>
        @if (subtitle()) {
          <p>{{ subtitle() }}</p>
        }
      </div>
      <div class="actions"><ng-content /></div>
    </div>
  `,
})
export class PageHeader {
  readonly title = input.required<string>();
  readonly subtitle = input('');
}

@Component({
  selector: 'app-empty-state',
  imports: [MatIconModule],
  template: `
    <div class="empty">
      <mat-icon>{{ icon() }}</mat-icon>
      <p>{{ message() }}</p>
    </div>
  `,
})
export class EmptyState {
  readonly message = input.required<string>();
  readonly icon = input('inbox');
}

export const STATUS_LABELS: Record<string, string> = {
  DRAFT: 'Borrador',
  SUBMITTED: 'Enviada',
  APPROVED: 'Aprobada',
  RECEIVED: 'Recibida',
  CANCELLED: 'Cancelada',
  PENDING: 'Pendiente',
  APPLIED: 'Aplicada',
  REJECTED: 'Rechazada',
  ACTIVE: 'Activa',
  DISABLED: 'Desactivada',
  PENDING_ACTIVATION: 'Sin activar',
  SENT: 'Enviado',
  FAILED: 'Fallido',
  PROCESSING: 'Procesando',
  EXTRACTED: 'Extraído',
  TIMED_OUT: 'Tiempo agotado',
  PENDING_REVIEW: 'Pendiente de revisión',
  ADMIN: 'Administrador',
  STANDARD: 'Estándar',
};

@Component({
  selector: 'app-status',
  template: `<span class="chip" [attr.data-status]="value()">{{ label() }}</span>`,
})
export class StatusChip {
  readonly value = input.required<string>();
  label(): string {
    return STATUS_LABELS[this.value()] ?? this.value();
  }
}
