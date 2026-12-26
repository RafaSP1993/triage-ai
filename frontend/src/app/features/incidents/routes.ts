import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    title: 'Incidents · TriageAI',
    loadComponent: () => import('./incidents-page').then((m) => m.IncidentsPage),
  },
  {
    path: 'new',
    title: 'Report an incident · TriageAI',
    loadComponent: () => import('./report-page').then((m) => m.ReportPage),
  },
  {
    path: ':id',
    title: 'Incident · TriageAI',
    loadComponent: () => import('./incident-page').then((m) => m.IncidentPage),
  },
  {
    path: ':id/edit',
    title: 'Edit incident · TriageAI',
    loadComponent: () => import('./edit-page').then((m) => m.EditPage),
  },
];
