import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { Observable, firstValueFrom } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { menuFor } from '../../layouts/menu';
import { adminGuard, authGuard } from '../guards/auth.guards';
import { authInterceptor } from '../interceptors/auth.interceptor';
import { Role } from '../models/api.models';
import { AuthService } from './auth.service';

describe('autenticación, guards y errores HTTP', () => {
  let auth: AuthService;
  let http: HttpTestingController;
  let navigate: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
    navigate = vi.fn().mockResolvedValue(true);
    TestBed.inject(Router).navigate = navigate as unknown as Router['navigate'];
  });

  afterEach(() => {
    auth.clear();
    http.verify();
  });

  async function signIn(role: Role): Promise<void> {
    const result = firstValueFrom(auth.login('user@example.test', 'Passw0rd1'));
    const login = http.expectOne('/api/v1/auth/login');
    expect(login.request.headers.has('Authorization')).toBe(false);
    login.flush({ accessToken: 'token-1', tokenType: 'Bearer', expiresIn: 900 });
    const me = http.expectOne('/api/v1/auth/me');
    expect(me.request.headers.get('Authorization')).toBe('Bearer token-1');
    me.flush({ id: 'u1', email: 'user@example.test', role });
    await result;
  }

  const run = (guard: typeof authGuard) =>
    firstValueFrom(
      TestBed.runInInjectionContext(() => guard({} as ActivatedRouteSnapshot, { url: '/audit' } as RouterStateSnapshot)) as Observable<boolean | UrlTree>,
    );

  it('inicia sesión y guarda el rol que devuelve el servidor', async () => {
    await signIn('ADMIN');
    expect(auth.isAdmin()).toBe(true);
    expect(auth.token()).toBe('token-1');
  });

  it('cierra la sesión en el servidor y localmente', async () => {
    await signIn('STANDARD');
    const done = firstValueFrom(auth.logout());
    http.expectOne('/api/v1/auth/logout').flush(null);
    await done;
    expect(auth.token()).toBeNull();
    expect(auth.user()).toBeNull();
  });

  it('no usa un token vencido', () => {
    sessionStorage.setItem('stockflow.token', 'old');
    sessionStorage.setItem('stockflow.expiresAt', String(Date.now() - 1));
    expect(auth.token()).toBeNull();
  });

  it('un 401 cierra la sesión y avisa de expiración', async () => {
    await signIn('STANDARD');
    TestBed.inject(HttpClient).get('/api/v1/documents').subscribe({ error: () => undefined });
    http.expectOne('/api/v1/documents').flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(auth.token()).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { reason: 'expired' } });
  });

  it('un 403 conserva la sesión', async () => {
    await signIn('STANDARD');
    TestBed.inject(HttpClient).get('/api/v1/admin/users').subscribe({ error: () => undefined });
    http.expectOne('/api/v1/admin/users').flush(null, { status: 403, statusText: 'Forbidden' });
    expect(auth.token()).toBe('token-1');
  });

  it('nunca envía el token fuera de la API propia', async () => {
    await signIn('STANDARD');
    TestBed.inject(HttpClient).get('https://example.test/api/v1/documents').subscribe();
    const external = http.expectOne('https://example.test/api/v1/documents');
    expect(external.request.headers.has('Authorization')).toBe(false);
    external.flush({});
  });

  it('el guard redirige al login sin sesión', async () => {
    const result = await run(authGuard);
    expect(String(result)).toBe('/login?returnUrl=%2Faudit');
  });

  it('el guard explica la expiración cuando había una sesión vencida', async () => {
    sessionStorage.setItem('stockflow.token', 'old');
    sessionStorage.setItem('stockflow.expiresAt', '1');
    expect(String(await run(authGuard))).toBe('/login?returnUrl=%2Faudit&reason=expired');
  });

  it('el guard de administración rechaza a un STANDARD y admite a un ADMIN', async () => {
    await signIn('STANDARD');
    expect(String(await run(adminGuard))).toBe('/forbidden');
    auth.user.set({ id: 'u1', email: 'user@example.test', role: 'ADMIN' });
    expect(await run(adminGuard)).toBe(true);
  });

  it('el menú oculta las secciones de administración a un STANDARD', () => {
    const paths = menuFor('STANDARD').map((i) => i.path);
    expect(paths).not.toContain('/users');
    expect(paths).not.toContain('/audit');
    expect(paths).not.toContain('/outbox');
    expect(menuFor('ADMIN').map((i) => i.path)).toEqual(expect.arrayContaining(['/users', '/audit', '/outbox']));
  });
});
