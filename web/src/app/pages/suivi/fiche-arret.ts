import { Component, OnDestroy, effect, inject, input, output, signal, untracked } from '@angular/core';

import { Api, heure, heureDe, messageErreur } from '../../core/api';
import { LIBELLES_ARRET, LIBELLES_INCIDENT } from '../../core/libelles';
import { ArretSuivi, DetailArret } from '../../core/modeles';

/** Au-delà, l'endroit où le chauffeur a validé est jugé loin de l'adresse du client. */
export const DISTANCE_SUSPECTE_M = 300;

/** Fiche d'un arrêt : ce qui était prévu, et la preuve de livraison ou l'incident. */
@Component({
  selector: 'app-fiche-arret',
  templateUrl: './fiche-arret.html',
  styleUrl: './fiche-arret.scss',
})
export class FicheArret implements OnDestroy {
  private readonly api = inject(Api);

  readonly arretId = input.required<string>();
  /** L'arrêt tel qu'il est sur la carte (pour ses coordonnées), s'il est connu. */
  readonly arret = input<ArretSuivi | undefined>();
  readonly fermer = output<void>();

  protected readonly detail = signal<DetailArret | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly photo = signal<string | null>(null);
  protected readonly signature = signal<string | null>(null);
  protected readonly erreurPhoto = signal<string | null>(null);

  protected readonly heure = heure;
  protected readonly heureDe = heureDe;
  protected readonly libelleStatut = (s: string) => LIBELLES_ARRET[s] ?? s;
  protected readonly libelleIncident = (t: string) => LIBELLES_INCIDENT[t] ?? t;

  constructor() {
    // Seul le changement d'arrêt relance le chargement (pas les signaux lus pendant celui-ci)
    effect(() => {
      const id = this.arretId();
      untracked(() => this.charger(id));
    });
  }

  ngOnDestroy(): void {
    this.liberer();
  }

  private charger(id: string): void {
    this.liberer();
    this.detail.set(null);
    this.erreur.set(null);
    this.erreurPhoto.set(null);
    this.api.detailArret(id).subscribe({
      next: (detail) => {
        if (detail.id !== this.arretId()) return; // une autre fiche a été ouverte entre-temps
        this.detail.set(detail);
        if (detail.livraison?.photo) this.chargerFichier(id, 'photo');
        if (detail.livraison?.signature) this.chargerFichier(id, 'signature');
      },
      error: (e) => this.erreur.set(messageErreur(e)),
    });
  }

  private chargerFichier(id: string, type: 'photo' | 'signature'): void {
    this.api.fichierPreuve(id, type).subscribe({
      next: (blob) => {
        if (id !== this.arretId()) return;
        (type === 'photo' ? this.photo : this.signature).set(URL.createObjectURL(blob));
      },
      error: () => this.erreurPhoto.set(`${type === 'photo' ? 'Photo' : 'Signature'} indisponible pour le moment`),
    });
  }

  /** Les images sont gardées en mémoire par le navigateur tant qu'on ne libère pas leur URL. */
  private liberer(): void {
    for (const url of [this.photo(), this.signature()]) {
      if (url) URL.revokeObjectURL(url);
    }
    this.photo.set(null);
    this.signature.set(null);
  }

  /** Distance entre l'adresse du client et l'endroit où le chauffeur a validé, en mètres. */
  protected ecart(): number | null {
    const l = this.detail()?.livraison;
    const a = this.arret();
    if (l?.latitude == null || l.longitude == null || a?.latitude == null || a.longitude == null) return null;
    return distanceMetres(a.latitude, a.longitude, l.latitude, l.longitude);
  }

  protected ecartTexte(metres: number): string {
    return metres < 1000 ? `${Math.round(metres)} m` : `${(metres / 1000).toFixed(1).replace('.', ',')} km`;
  }

  protected readonly suspect = (metres: number) => metres > DISTANCE_SUSPECTE_M;
}

/** Distance à vol d'oiseau (formule de haversine). */
export function distanceMetres(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const rad = (d: number) => (d * Math.PI) / 180;
  const a =
    Math.sin(rad(lat2 - lat1) / 2) ** 2 +
    Math.cos(rad(lat1)) * Math.cos(rad(lat2)) * Math.sin(rad(lon2 - lon1) / 2) ** 2;
  return 2 * 6_371_000 * Math.asin(Math.sqrt(a));
}
