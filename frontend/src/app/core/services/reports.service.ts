import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { ApprovalGroup, Granularity, PermissionGroup, Report } from '../models/api.models';
import { DateRange } from './dates';

@Injectable({ providedIn: 'root' })
export class ReportsService {
  private readonly http = inject(HttpClient);

  permissionRequests(range: DateRange, granularity: Granularity) {
    return this.http.get<Report<PermissionGroup>>('/api/v1/reports/permission-requests', {
      params: this.params(range, granularity),
    });
  }
  approvalEfficiency(range: DateRange, granularity: Granularity) {
    return this.http.get<Report<ApprovalGroup> & { unit: string }>('/api/v1/reports/purchase-order-approval-efficiency', {
      params: this.params(range, granularity),
    });
  }
  private params(range: DateRange, granularity: Granularity) {
    return new HttpParams({ fromObject: { ...range, granularity } as Record<string, string> });
  }
}
