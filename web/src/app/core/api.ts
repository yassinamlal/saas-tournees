import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import {
  Chauffeur,
  Commande,
  CreerCommande,
  CreerTournee,
  DetailArret,
  EnregistrerVehicule,
  PropositionImportIa,
  PropositionTournees,
  RapportImport,
  SuiviClient,
  TableauDeBord,
  SuiviDuJour,
  Tournee,
  Vehicule,
} from './modeles';

/**
 * Appels à l'API du backend. En développement, /api est relayé vers http://localhost:8080
 * par le serveur Angular (proxy.conf.json) ; le jeton Keycloak est ajouté automatiquement.
 */
@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  commandes(date: string): Observable<Commande[]> {
    return this.http.get<Commande[]>('/api/commandes', { params: { date } });
  }

  creerCommande(commande: CreerCommande): Observable<Commande> {
    return this.http.post<Commande>('/api/commandes', commande);
  }

  importerCsv(fichier: File): Observable<RapportImport> {
    const formulaire = new FormData();
    formulaire.append('fichier', fichier);
    return this.http.post<RapportImport>('/api/commandes/import', formulaire);
  }

  analyserAvecIa(texte: string, fichier: File | null): Observable<PropositionImportIa> {
    const formulaire = new FormData();
    if (texte.trim()) {
      formulaire.append('texte', new Blob([texte], { type: 'text/plain;charset=UTF-8' }));
    }
    if (fichier) {
      formulaire.append('fichier', fichier);
    }
    return this.http.post<PropositionImportIa>('/api/commandes/import-ia/analyse', formulaire);
  }

  confirmerImportIa(commandes: CreerCommande[]): Observable<RapportImport> {
    return this.http.post<RapportImport>('/api/commandes/import-ia/confirmer', { commandes });
  }

  chauffeurs(): Observable<Chauffeur[]> {
    return this.http.get<Chauffeur[]>('/api/chauffeurs');
  }

  vehicules(): Observable<Vehicule[]> {
    return this.http.get<Vehicule[]>('/api/vehicules');
  }

  creerVehicule(vehicule: EnregistrerVehicule): Observable<Vehicule> {
    return this.http.post<Vehicule>('/api/vehicules', vehicule);
  }

  modifierVehicule(id: string, vehicule: EnregistrerVehicule): Observable<Vehicule> {
    return this.http.put<Vehicule>(`/api/vehicules/${id}`, vehicule);
  }

  supprimerVehicule(id: string): Observable<void> {
    return this.http.delete<void>(`/api/vehicules/${id}`);
  }

  detailArret(id: string): Observable<DetailArret> {
    return this.http.get<DetailArret>(`/api/arrets/${id}`);
  }

  /** Photo ou signature d'une livraison ; chargée avec le jeton, puis affichée via une URL locale. */
  fichierPreuve(id: string, type: 'photo' | 'signature'): Observable<Blob> {
    return this.http.get(`/api/arrets/${id}/${type}`, { responseType: 'blob' });
  }

  tableauDeBord(du: string, au: string): Observable<TableauDeBord> {
    return this.http.get<TableauDeBord>('/api/tableau-de-bord', { params: { du, au } });
  }

  /** Page publique du client (sans compte) : le jeton du lien suffit. */
  suiviClient(jeton: string): Observable<SuiviClient> {
    return this.http.get<SuiviClient>(`/api/public/suivi/${encodeURIComponent(jeton)}`);
  }

  suivi(date: string): Observable<SuiviDuJour> {
    return this.http.get<SuiviDuJour>('/api/suivi', { params: { date } });
  }

  tournees(date: string): Observable<Tournee[]> {
    return this.http.get<Tournee[]>('/api/tournees', { params: { date } });
  }

  creerTournee(tournee: CreerTournee): Observable<Tournee> {
    return this.http.post<Tournee>('/api/tournees', tournee);
  }

  /** Propose les tournées du jour (Timefold + OSRM). Rien n'est enregistré. */
  optimiser(date: string): Observable<PropositionTournees> {
    return this.http.post<PropositionTournees>('/api/optimisation', null, { params: { date } });
  }
}

/**
 * Message lisible pour une erreur HTTP : le détail renvoyé par le backend (ProblemDetail ou
 * ResponseStatusException) s'il existe, sinon un message selon le code.
 */
export function messageErreur(erreur: unknown): string {
  if (!(erreur instanceof HttpErrorResponse)) {
    return 'Erreur inattendue';
  }
  const corps = erreur.error as { detail?: string; message?: string } | null;
  if (corps && typeof corps === 'object' && (corps.detail || corps.message)) {
    return (corps.detail || corps.message) as string;
  }
  switch (erreur.status) {
    case 0:
      return 'Serveur injoignable : le backend est-il lancé sur le port 8080 ?';
    case 401:
      return 'Session expirée, reconnecte-toi';
    case 403:
      return "Tu n'as pas les droits pour cette action";
    case 413:
      return 'Fichier trop volumineux';
    default:
      return `Erreur ${erreur.status}`;
  }
}

/** Date du jour à Paris, au format AAAA-MM-JJ. */
export function aujourdhui(): string {
  return new Intl.DateTimeFormat('fr-CA', { timeZone: 'Europe/Paris' }).format(new Date());
}

/** Même règle que le serveur : quelque chose@domaine.extension, sans espace. */
export const EMAIL_VALIDE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** Numéro saisi plausible : chiffres, espaces, points, tirets, parenthèses, « + » ; 10 à 15 chiffres. */
export function telephoneValide(numero: string): boolean {
  const chiffres = numero.replace(/\D/g, '');
  return /^\+?[\d\s.()-]+$/.test(numero.trim()) && chiffres.length >= 10 && chiffres.length <= 15;
}

/** Heure à Paris (HH:MM) d'un instant ISO renvoyé par l'API. */
export function heureDe(instant: string | null | undefined): string {
  if (!instant) return '';
  return new Intl.DateTimeFormat('fr-FR', { timeZone: 'Europe/Paris', hour: '2-digit', minute: '2-digit' }).format(
    new Date(instant),
  );
}

/** « 08:00:00 » → « 08:00 ». */
export function heure(valeur: string | null | undefined): string {
  return valeur ? valeur.slice(0, 5) : '';
}
