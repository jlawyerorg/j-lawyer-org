import { inject } from '@angular/core';
import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, map, of, switchMap, throwError } from 'rxjs';
import { API_ROOT, AUTH_BASE } from '../api';
import { AuthService } from './auth.service';

/** A protected REST call: hits the API but is not one of the public auth endpoints. */
function isProtectedApiRequest(url: string): boolean {
  return url.includes(API_ROOT) && !url.includes(AUTH_BASE);
}

/**
 * Attaches the Bearer access token to protected API requests. On a 401 the token is renewed once
 * via the refresh cookie and the request repeated (the server rejected it before processing); the
 * user is signed out only if that is refused, too (design.md Decision 5). The public auth endpoints
 * (login/refresh/logout) are left untouched — they carry no bearer and manage their own errors via
 * AuthService — as are static assets (e.g. i18n/*.json).
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const token = auth.token;
  if (!isProtectedApiRequest(req.url) || !token) {
    return next(req);
  }
  const send = (bearer: string) => next(req.clone({ setHeaders: { Authorization: `Bearer ${bearer}` } }));
  const signOutOn401 = (err: unknown) => {
    if (isUnauthorized(err) && auth.isAuthenticated()) {
      auth.logout();
    }
    return throwError(() => err);
  };

  return send(token).pipe(
    catchError((err: unknown) => {
      if (!isUnauthorized(err)) {
        return throwError(() => err);
      }
      const current = auth.token;
      if (!current) {
        return throwError(() => err); // signed out in the meantime
      }
      // another request may have renewed the token already
      const renewed$ = current !== token ? of(current) : auth.renew().pipe(map((s) => s.token));
      return renewed$.pipe(switchMap(send), catchError(signOutOn401));
    }),
  );
};

function isUnauthorized(err: unknown): boolean {
  return err instanceof HttpErrorResponse && err.status === 401;
}
