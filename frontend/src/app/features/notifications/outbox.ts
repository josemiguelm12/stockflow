import { Component, inject, signal } from '@angular/core';
import { PageEvent } from '@angular/material/paginator';
import { OutboundEmail, Page } from '../../core/models/api.models';
import { NotificationsService } from '../../core/services/notifications.service';
import { UiService } from '../../core/services/ui.service';
import { PAGE_IMPORTS } from '../page-imports';

@Component({
  selector: 'app-outbox',
  imports: [...PAGE_IMPORTS],
  template: `
    <app-page-header title="Cola de correo" subtitle="Estado de entrega del outbox (solo administradores)">
      <button mat-stroked-button (click)="load()"><mat-icon>refresh</mat-icon>Actualizar</button>
    </app-page-header>
    <mat-card>
      <div class="filters">
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>Estado</mat-label>
          <mat-select [(ngModel)]="state" (selectionChange)="page = 0; load()">
            <mat-option value="">Todos</mat-option>
            <mat-option value="PENDING">Pendiente</mat-option>
            <mat-option value="SENT">Enviado</mat-option>
            <mat-option value="FAILED">Fallido</mat-option>
          </mat-select>
        </mat-form-field>
      </div>
      @if (data()?.items?.length) {
        <div class="table-wrap">
          <table class="data">
            <thead><tr><th>Destinatario</th><th>Plantilla</th><th>Estado</th><th>Intentos</th><th>Encolado</th><th>Último error</th></tr></thead>
            <tbody>
              @for (mail of data()?.items; track mail.id) {
                <tr>
                  <td>{{ mail.recipient }}</td>
                  <td><small>{{ mail.templateKey }}</small></td>
                  <td><app-status [value]="mail.state" /></td>
                  <td>{{ mail.attemptCount }}</td>
                  <td>{{ mail.enqueuedAt | date: 'short' }}</td>
                  <td><small>{{ mail.lastError ?? '—' }}</small></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      } @else {
        <app-empty-state message="La cola está vacía para ese filtro." icon="outgoing_mail" />
      }
      <mat-paginator [length]="data()?.totalElements ?? 0" [pageIndex]="page" [pageSize]="size" (page)="onPage($event)" hidePageSize />
    </mat-card>
  `,
})
export class OutboxPage {
  private readonly service = inject(NotificationsService);
  private readonly ui = inject(UiService);
  readonly data = signal<Page<OutboundEmail> | null>(null);
  state = '';
  page = 0;
  readonly size = 20;

  constructor() {
    this.load();
  }

  load(): void {
    this.service.outbox(this.page, this.size, this.state).subscribe({ next: (p) => this.data.set(p), error: (e: unknown) => this.ui.error(e) });
  }

  onPage(event: PageEvent): void {
    this.page = event.pageIndex;
    this.load();
  }
}
