import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { AuditEntityType, AuditEntry, Page } from '../models/api.models';
import { DateRange } from './dates';

export interface AuditQuery extends DateRange { page: number; size: number; userId?: string; entityType?: AuditEntityType | ''; }

@Injectable({ providedIn: 'root' })
export class AuditService {
  private readonly http = inject(HttpClient);

  list(query: AuditQuery) {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(query)) {
      if (value !== undefined && value !== '') {
        params = params.set(key, String(value));
      }
    }
    return this.http.get<Page<AuditEntry>>('/api/v1/admin/audit-logs', { params });
  }
}
