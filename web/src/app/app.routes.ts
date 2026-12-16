import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'commandes' },
  {
    path: 'tableau-de-bord',
    title: 'Tableau de bord',
    loadComponent: () => import('./pages/tableau-de-bord/tableau-de-bord').then((m) => m.TableauDeBordPage),
  },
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
  {
    // Page publique du client livré (lien des e-mails), sans connexion
    path: 'ma-livraison/:jeton',
    title: 'Suivi de ma livraison',
    loadComponent: () => import('./pages/ma-livraison/ma-livraison').then((m) => m.MaLivraison),
  },
  { path: '**', redirectTo: 'commandes' },
];
