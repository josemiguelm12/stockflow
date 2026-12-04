import { Component, inject, signal } from '@angular/core';
import { PageEvent } from '@angular/material/paginator';
import { Notification, Page } from '../../core/models/api.models';
import { NotificationsService } from '../../core/services/notifications.service';
import { UiService } from '../../core/services/ui.service';
import { PAGE_IMPORTS } from '../page-imports';
import { EmailPreference } from './email-preference';

@Component({
  selector: 'app-notifications',
  imports: [...PAGE_IMPORTS, EmailPreference],
  template: `
    <app-page-header title="Notificaciones" [subtitle]="service.unread() + ' sin leer'" />
    <app-email-preference />
    <mat-card>
      <div class="filters">
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>Mostrar</mat-label>
          <mat-select [(ngModel)]="filter" (selectionChange)="page = 0; load()">
            <mat-option value="all">Todas</mat-option>
            <mat-option value="unread">Sin leer</mat-option>
            <mat-option value="read">Leídas</mat-option>
          </mat-select>
        </mat-form-field>
      </div>
      @if (data()?.items?.length) {
        <ul class="inbox">
          @for (item of data()?.items; track item.id) {
            <li [class.unread]="!item.read">
              <mat-icon>{{ item.read ? 'drafts' : 'mark_email_unread' }}</mat-icon>
              <div class="grow">
                <strong>{{ item.title }}</strong>
                <p class="pre">{{ item.message }}</p>
                <small class="muted">{{ item.createdAt | date: 'medium' }}@if (item.readAt) { · leída {{ item.readAt | date: 'short' }}}</small>
              </div>
              @if (!item.read) {
                <button mat-stroked-button (click)="markRead(item)" data-testid="mark-read">Marcar como leída</button>
              }
            </li>
          }
        </ul>
      } @else {
        <app-empty-state message="No hay notificaciones." icon="notifications_none" />
      }
      <mat-paginator [length]="data()?.totalElements ?? 0" [pageIndex]="page" [pageSize]="size" (page)="onPage($event)" hidePageSize />
    </mat-card>
  `,
})
export class NotificationsPage {
  readonly service = inject(NotificationsService);
  private readonly ui = inject(UiService);
  readonly data = signal<Page<Notification> | null>(null);
  filter: 'all' | 'unread' | 'read' = 'all';
  page = 0;
  readonly size = 10;

  constructor() {
    this.load();
  }

  load(): void {
    const read = this.filter === 'all' ? undefined : this.filter === 'read';
    this.service.list(this.page, this.size, read).subscribe({ next: (p) => this.data.set(p), error: (e: unknown) => this.ui.error(e) });
  }

  onPage(event: PageEvent): void {
    this.page = event.pageIndex;
    this.load();
  }

  markRead(item: Notification): void {
    this.service.markRead(item.id).subscribe({ next: () => this.load(), error: (e: unknown) => this.ui.error(e) });
  }
}
