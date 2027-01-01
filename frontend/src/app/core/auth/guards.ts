import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { AuthStore } from './auth-store';

/** Sends visitors to the login page, which returns them here afterwards. */
export const signedInGuard: CanActivateFn = (_route, state) =>
  inject(AuthStore).validToken() !== null ||
  inject(Router).createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });

/** Used after {@link signedInGuard}. The API checks the role again on every call. */
export const adminGuard: CanActivateFn = () =>
  inject(AuthStore).isAdmin() || inject(Router).createUrlTree(['/']);

/** Keeps signed-in users out of the login and sign-up pages. */
export const visitorGuard: CanActivateFn = () =>
  inject(AuthStore).validToken() === null || inject(Router).createUrlTree(['/']);

/** For AGENT and ADMIN. Used after {@link signedInGuard}. The API checks the role again. */
export const agentGuard: CanActivateFn = () =>
  inject(AuthStore).handlesIncidents() || inject(Router).createUrlTree(['/']);
