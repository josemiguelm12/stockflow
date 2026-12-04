import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { AccountStatus, AdminUser, Page, Role } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class UsersService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/admin/users';

  list(page: number, size: number) {
    return this.http.get<Page<AdminUser>>(this.base, { params: { page, size } });
  }
  changeRole(id: string, role: Role) {
    return this.http.patch<void>(`${this.base}/${id}/role`, { role });
  }
  changeStatus(id: string, accountStatus: AccountStatus) {
    return this.http.patch<void>(`${this.base}/${id}/status`, { accountStatus });
  }
  forcePasswordReset(id: string) {
    return this.http.post<void>(`${this.base}/${id}/force-password-reset`, null);
  }
}
