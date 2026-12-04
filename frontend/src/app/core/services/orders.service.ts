import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { OrderAction, OrderStatus, Page, PurchaseOrder } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class OrdersService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/purchase-orders';

  list(page: number, size: number, status: OrderStatus | '' = '') {
    let params = new HttpParams().set('page', page).set('size', size);
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<Page<PurchaseOrder>>(this.base, { params });
  }
  get(id: string) {
    return this.http.get<PurchaseOrder>(`${this.base}/${encodeURIComponent(id)}`);
  }
  create(supplierId: string | null) {
    return this.http.post<{ id: string }>(this.base, supplierId ? { supplierId } : {});
  }
  transition(id: string, action: OrderAction) {
    return this.http.post<void>(`${this.base}/${encodeURIComponent(id)}/${action}`, null);
  }
}
