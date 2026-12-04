import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { tap } from 'rxjs';
import { Notification, NotificationPreferences, OutboundEmail, Page } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class NotificationsService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/notifications';

  readonly unread = signal(0);

  list(page: number, size: number, read?: boolean) {
    let params = new HttpParams().set('page', page).set('size', size);
    if (read !== undefined) {
      params = params.set('read', read);
    }
    return this.http.get<Page<Notification>>(this.base, { params });
  }
  refreshUnread(): void {
    this.list(0, 1, false).subscribe({ next: (page) => this.unread.set(page.totalElements), error: () => undefined });
  }
  markRead(id: string) {
    return this.http.post<Notification>(`${this.base}/${id}/read`, null).pipe(tap(() => this.refreshUnread()));
  }
  preferences() {
    return this.http.get<NotificationPreferences>(`${this.base}/preferences`);
  }
  updatePreferences(functionalEmailEnabled: boolean) {
    return this.http.patch<NotificationPreferences>(`${this.base}/preferences`, { functionalEmailEnabled });
  }
  outbox(page: number, size: number, state: string) {
    let params = new HttpParams().set('page', page).set('size', size);
    if (state) {
      params = params.set('state', state);
    }
    return this.http.get<Page<OutboundEmail>>('/api/v1/admin/outbound-emails', { params });
  }
}
