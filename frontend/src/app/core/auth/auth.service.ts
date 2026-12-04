import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, finalize, map, of, switchMap, tap } from 'rxjs';
import { LoginResponse, Me } from '../models/api.models';

const TOKEN_KEY = 'stockflow.token';
const EXPIRY_KEY = 'stockflow.expiresAt';

/**
 * Sesión por JWT Bearer (15 minutos, sin cookies ni refresco). El token vive en sessionStorage: se pierde al cerrar
 * la pestaña. El rol siempre se lee de /auth/me; la autorización real la aplica el backend.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private expiryTimer: ReturnType<typeof setTimeout> | undefined;

  readonly user = signal<Me | null>(null);
  readonly isAdmin = computed(() => this.user()?.role === 'ADMIN');

  token(): string | null {
    const token = sessionStorage.getItem(TOKEN_KEY);
    const expiresAt = Number(sessionStorage.getItem(EXPIRY_KEY) ?? 0);
    if (!token || Date.now() >= expiresAt) {
      return null;
    }
    return token;
  }

  login(email: string, password: string): Observable<Me> {
    return this.http.post<LoginResponse>('/api/v1/auth/login', { email, password }).pipe(
      tap((response) => {
        sessionStorage.setItem(TOKEN_KEY, response.accessToken);
        sessionStorage.setItem(EXPIRY_KEY, String(Date.now() + response.expiresIn * 1000));
      }),
      switchMap(() => this.loadUser()),
    );
  }

  hasStoredSession(): boolean {
    return sessionStorage.getItem(TOKEN_KEY) !== null;
  }

  loadUser(): Observable<Me> {
    return this.http.get<Me>('/api/v1/auth/me').pipe(
      tap((me) => {
        this.user.set(me);
        this.scheduleExpiry();
      }),
    );
  }

  /** Verdadero si hay una sesión utilizable; recupera el usuario tras recargar la página. */
  ensureSession(): Observable<boolean> {
    if (!this.token()) {
      this.clear();
      return of(false);
    }
    if (this.user()) {
      return of(true);
    }
    return this.loadUser().pipe(
      map(() => true),
      catchError(() => of(false)),
    );
  }

  logout(): Observable<unknown> {
    return this.http.post('/api/v1/auth/logout', null).pipe(
      catchError(() => of(null)),
      finalize(() => {
        this.clear();
        void this.router.navigate(['/login']);
      }),
    );
  }

  expire(): void {
    this.clear();
    void this.router.navigate(['/login'], { queryParams: { reason: 'expired' } });
  }

  clear(): void {
    clearTimeout(this.expiryTimer);
    sessionStorage.removeItem(TOKEN_KEY);
    sessionStorage.removeItem(EXPIRY_KEY);
    this.user.set(null);
  }

  private scheduleExpiry(): void {
    clearTimeout(this.expiryTimer);
    const remaining = Number(sessionStorage.getItem(EXPIRY_KEY) ?? 0) - Date.now();
    if (remaining > 0) {
      this.expiryTimer = setTimeout(() => this.expire(), remaining);
    }
  }

  register(email: string, password: string) {
    return this.http.post('/api/v1/auth/register', { email, password });
  }

  activate(token: string) {
    return this.http.post<void>('/api/v1/auth/activate', { token });
  }

  resendActivation(email: string) {
    return this.http.post('/api/v1/auth/resend-activation', { email });
  }

  forgotPassword(email: string) {
    return this.http.post('/api/v1/auth/password/forgot', { email });
  }

  resetPassword(token: string, newPassword: string) {
    return this.http.post<void>('/api/v1/auth/password/reset', { token, newPassword });
  }

  changePassword(currentPassword: string, newPassword: string) {
    return this.http.post<void>('/api/v1/auth/password/change', { currentPassword, newPassword });
  }
}
