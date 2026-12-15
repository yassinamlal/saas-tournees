import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'commandes' },
  {
    path: 'commandes',
    title: 'Commandes',
    loadComponent: () => import('./pages/commandes/commandes').then((m) => m.Commandes),
  },
  {
    path: 'import-csv',
    title: 'Import CSV',
    loadComponent: () => import('./pages/import-csv/import-csv').then((m) => m.ImportCsv),
  },
  {
    path: 'import-ia',
    title: 'Import IA',
    loadComponent: () => import('./pages/import-ia/import-ia').then((m) => m.ImportIa),
  },
  {
    path: 'tournees',
    title: 'Tournées',
    loadComponent: () => import('./pages/tournees/tournees').then((m) => m.Tournees),
  },
  {
    path: 'suivi',
    title: 'Suivi',
    loadComponent: () => import('./pages/suivi/suivi').then((m) => m.Suivi),
  },
  {
    path: 'vehicules',
    title: 'Véhicules',
    loadComponent: () => import('./pages/vehicules/vehicules').then((m) => m.Vehicules),
  },
  { path: '**', redirectTo: 'commandes' },
];
