import { Routes } from '@angular/router';

import { adminGuard, agentGuard, signedInGuard, visitorGuard } from './core/auth/guards';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'incidents' },
  {
    path: 'login',
    title: 'Log in · TriageAI',
    canActivate: [visitorGuard],
    loadComponent: () => import('./features/auth/login-page').then((m) => m.LoginPage),
  },
  {
    path: 'signup',
    title: 'Sign up · TriageAI',
    canActivate: [visitorGuard],
    loadComponent: () => import('./features/auth/sign-up-page').then((m) => m.SignUpPage),
  },
  {
    path: 'incidents',
    canActivate: [signedInGuard],
    loadChildren: () => import('./features/incidents/routes').then((m) => m.routes),
  },
  {
    path: 'dashboard',
    title: 'Dashboard · TriageAI',
    canActivate: [signedInGuard, agentGuard],
    loadComponent: () => import('./features/dashboard/dashboard-page').then((m) => m.DashboardPage),
  },
  {
    path: 'account',
    title: 'My account · TriageAI',
    canActivate: [signedInGuard],
    loadComponent: () => import('./features/account/account-page').then((m) => m.AccountPage),
  },
  {
    path: 'admin/users',
    title: 'Accounts · TriageAI',
    canActivate: [signedInGuard, adminGuard],
    loadComponent: () =>
      import('./features/administration/accounts-page').then((m) => m.AccountsPage),
  },
  { path: '**', redirectTo: '' },
];
