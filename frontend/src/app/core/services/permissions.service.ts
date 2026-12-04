import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { map } from 'rxjs';
import { Page, PendingPermissionRequest, PermissionRequest, PermissionStatus } from '../models/api.models';

export const ORDER_PERMISSION = 'PURCHASE_ORDER_CREATE';

@Injectable({ providedIn: 'root' })
export class PermissionsService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/permission-requests';

  create() {
    return this.http.post<{ id: string; status: PermissionStatus }>(this.base, { permissionCode: ORDER_PERMISSION });
  }
  pending() {
    return this.http.get<PendingPermissionRequest[]>(`${this.base}/pending`);
  }
  history(options: { page: number; size: number; mine?: boolean; status?: PermissionStatus | '' }) {
    let params = new HttpParams().set('page', options.page).set('size', options.size);
    if (options.mine) {
      params = params.set('mine', true);
    }
    if (options.status) {
      params = params.set('status', options.status);
    }
    return this.http.get<Page<PermissionRequest>>(this.base, { params });
  }
  /** El permiso está concedido cuando existe una solicitud propia aplicada. */
  hasOrderPermission() {
    return this.history({ page: 0, size: 1, mine: true, status: 'APPLIED' }).pipe(map((p) => p.totalElements > 0));
  }
  approve(id: string) {
    return this.http.post<void>(`${this.base}/${id}/approve`, null);
  }
  reject(id: string, reason: string) {
    return this.http.post<void>(`${this.base}/${id}/reject`, { reason });
  }
}
