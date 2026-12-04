import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { AuthService } from '../auth/auth.service';

/** Añade el Bearer solo a la API propia (rutas relativas) y cierra la sesión ante un 401 de una sesión enviada. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const isApi = request.url.startsWith('/api/');
  const token = isApi ? auth.token() : null;
  const isPublic = /\/api\/v1\/auth\/(login|register|activate|resend-activation|password\/(forgot|reset))$/.test(request.url);
  const authorized = token && !isPublic ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request;

  return next(authorized).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && isApi && !isPublic) {
        auth.expire();
      }
      return throwError(() => error);
    }),
  );
};
