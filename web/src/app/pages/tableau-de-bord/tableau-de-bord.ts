import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Api, aujourdhui, messageErreur } from '../../core/api';
import { LIBELLES_INCIDENT } from '../../core/libelles';
import { TableauDeBord } from '../../core/modeles';

export type Periode = 'jour' | 'semaine' | 'mois';

/** Du … au … inclus pour une période qui se termine aujourd'hui. */
export function bornes(periode: Periode, fin: string): { du: string; au: string } {
  const jours = periode === 'jour' ? 0 : periode === 'semaine' ? 6 : 29;
  const d = new Date(fin + 'T00:00:00Z');
  d.setUTCDate(d.getUTCDate() - jours);
  return { du: d.toISOString().substring(0, 10), au: fin };
}

/** Graduations rondes de l'axe vertical : 0 … un maximum « propre » ≥ max, en 3 ou 4 pas. */
export function graduations(max: number): number[] {
  if (max <= 0) return [0];
  const brut = max / 4;
  const puissance = Math.pow(10, Math.floor(Math.log10(brut)));
  const pas = [1, 2, 5, 10].map((m) => m * puissance).find((p) => p >= brut) ?? brut;
  const pasEntier = Math.max(1, Math.ceil(pas));
  const valeurs: number[] = [];
  for (let v = 0; v < max + pasEntier; v += pasEntier) valeurs.push(v);
  return valeurs;
}

/** « 13 min de retard », « 5 min d'avance », « à l'heure ». */
export function ecart(minutes: number | null): string {
  if (minutes === null) return '—';
  if (minutes === 0) return "à l'heure";
  return minutes > 0 ? `${minutes} min de retard` : `${-minutes} min d'avance`;
}

/** « 1 livrée », « 3 livrées » : singulier pour 0 et 1, comme en français. */
export function accord(n: number, singulier: string, pluriel: string): string {
  return `${n} ${n > 1 ? pluriel : singulier}`;
}

export function pourcent(valeur: number | null): string {
  return valeur === null ? '—' : `${valeur.toLocaleString('fr-FR')} %`;
}

const JOUR_COURT = new Intl.DateTimeFormat('fr-FR', { weekday: 'short', day: 'numeric', timeZone: 'UTC' });
const JOUR_LONG = new Intl.DateTimeFormat('fr-FR', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' });

export function jourCourt(date: string): string {
  return JOUR_COURT.format(new Date(date + 'T00:00:00Z'));
}

export function jourLong(date: string): string {
  return JOUR_LONG.format(new Date(date + 'T00:00:00Z'));
}

@Component({
  selector: 'app-tableau-de-bord',
  imports: [FormsModule],
  templateUrl: './tableau-de-bord.html',
  styleUrl: './tableau-de-bord.scss',
})
export class TableauDeBordPage {
  private readonly api = inject(Api);

  protected readonly periode = signal<Periode | null>('semaine');
  protected du = '';
  protected au = '';
  protected readonly donnees = signal<TableauDeBord | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  /** Index du jour survolé dans le graphique, pour l'infobulle. */
  protected readonly survol = signal<number | null>(null);

  protected readonly motifs = LIBELLES_INCIDENT;
  protected readonly ecart = ecart;
  protected readonly pourcent = pourcent;
  protected readonly accord = accord;
  protected readonly jourLong = jourLong;

  /** Axe vertical commun à toutes les colonnes. */
  protected readonly axe = computed(() => {
    const jours = this.donnees()?.parJour ?? [];
    return graduations(Math.max(0, ...jours.map((j) => j.livrees + j.nonLivrees + j.enAttente)));
  });
  protected readonly axeMax = computed(() => this.axe()[this.axe().length - 1] || 1);

  /** Une étiquette de jour sur n, pour qu'elles ne se chevauchent pas sur 30 jours. */
  protected readonly pasEtiquettes = computed(() => {
    const n = this.donnees()?.parJour.length ?? 0;
    return n <= 10 ? 1 : n <= 31 ? 5 : 10;
  });
  protected readonly jourCourt = jourCourt;

  protected readonly motifMax = computed(() => Math.max(1, ...(this.donnees()?.echecsParMotif ?? []).map((m) => m.nombre)));

  constructor() {
    this.choisir('semaine');
  }

  protected choisir(periode: Periode): void {
    const b = bornes(periode, aujourdhui());
    this.periode.set(periode);
    this.du = b.du;
    this.au = b.au;
    this.charger();
  }

  protected datesModifiees(): void {
    this.periode.set(null);
    if (this.du && this.au) this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.tableauDeBord(this.du, this.au).subscribe({
      next: (t) => {
        this.donnees.set(t);
        this.chargement.set(false);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.chargement.set(false);
      },
    });
  }

  /** Hauteur d'un segment en % de la zone de tracé. */
  protected hauteur(valeur: number): number {
    return (100 * valeur) / this.axeMax();
  }
}
