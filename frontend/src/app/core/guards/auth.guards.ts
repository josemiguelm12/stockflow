import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from '../auth/auth.service';

/** Si había una sesión guardada y ya no sirve, el login lo explica. Se calcula antes de comprobarla. */
function loginParams(auth: AuthService, returnUrl: string) {
  return auth.hasStoredSession() ? { returnUrl, reason: 'expired' } : { returnUrl };
}

export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const queryParams = loginParams(auth, state.url);
  return auth.ensureSession().pipe(map((ok) => ok || router.createUrlTree(['/login'], { queryParams })));
};

export const adminGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const queryParams = loginParams(auth, state.url);
  return auth.ensureSession().pipe(
    map((ok) => {
      if (!ok) {
        return router.createUrlTree(['/login'], { queryParams });
      }
      return auth.isAdmin() || router.createUrlTree(['/forbidden']);
    }),
  );
};

export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.ensureSession().pipe(map((ok) => !ok || router.createUrlTree(['/dashboard'])));
};
