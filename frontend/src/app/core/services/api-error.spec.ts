import { HttpErrorResponse } from '@angular/common/http';
import { describe, expect, it } from 'vitest';
import { loginError, safeReturnUrl } from '../../features/auth/login';
import { errorMessage } from './api-error';

const failure = (status: number, body: unknown = null) => new HttpErrorResponse({ status, error: body });

describe('mensajes de error HTTP', () => {
  it('distingue los códigos sin exponer detalles internos', () => {
    expect(errorMessage(failure(403))).toContain('No tiene permiso');
    expect(errorMessage(failure(409))).toContain('estado actual');
    expect(errorMessage(failure(429))).toContain('Demasiadas');
    expect(errorMessage(failure(500, { detail: 'SQL secreto' }))).not.toContain('SQL');
    expect(errorMessage(failure(503, null), { 503: 'Mindee no disponible' })).toBe('Mindee no disponible (HTTP 503)');
    expect(errorMessage(new Error('x'))).toBe('Ocurrió un error inesperado.');
  });

  it('explica el 403 del inicio de sesión', () => {
    expect(loginError(failure(403, { title: 'Password reset required' }))).toContain('restablecer');
    expect(loginError(failure(403, { title: 'Forbidden' }))).toContain('no está activa');
  });

  it('solo vuelve a rutas internas tras iniciar sesión', () => {
    expect(safeReturnUrl('/audit')).toBe('/audit');
    expect(safeReturnUrl('//evil.test')).toBe('/dashboard');
    expect(safeReturnUrl('https://evil.test')).toBe('/dashboard');
    expect(safeReturnUrl(undefined)).toBe('/dashboard');
  });
});
