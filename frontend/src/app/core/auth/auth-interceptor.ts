import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { tap } from 'rxjs';

import { login, signUp } from '../../api/functions';
import { AuthStore } from './auth-store';
import { LoginState } from './login-state';

function isPublic(request: HttpRequest<unknown>): boolean {
  return request.method === 'POST' && [login.PATH, signUp.PATH].includes(request.url);
}

/** Adds the token to the API calls that need it, and returns to the login page when it is rejected. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith('/api/') || isPublic(request)) {
    return next(request);
  }
  const auth = inject(AuthStore);
  const router = inject(Router);
  const token = auth.validToken();
  const authorized = token
    ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : request;

  return next(authorized).pipe(
    tap({
      error: (error: unknown) => {
        // Another call may have failed first, or the user may have logged in again meanwhile.
        const isCurrent = auth.validToken() === token;
        if (error instanceof HttpErrorResponse && error.status === 401 && isCurrent) {
          auth.clear();
          const state: LoginState = { notice: 'Your session has ended. Log in again.' };
          void router.navigate(['/login'], { queryParams: { returnUrl: router.url }, state });
        }
      },
    }),
  );
};
