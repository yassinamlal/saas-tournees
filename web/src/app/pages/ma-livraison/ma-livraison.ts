import { Component, DestroyRef, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';

import { Api } from '../../core/api';
import { SuiviClient } from '../../core/modeles';

/** Actualisation automatique tant que la livraison n'est pas terminée. */
export const ACTUALISATION_MS = 60_000;
/** En dessous, on annonce que le livreur arrive « d'un instant à l'autre ». */
const IMMINENT_MS = 5 * 60_000;

const HEURE = new Intl.DateTimeFormat('fr-FR', { hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Paris' });
const JOUR = new Intl.DateTimeFormat('fr-FR', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' });

export function heureParis(instant: string | null): string {
  return instant ? HEURE.format(new Date(instant)) : '';
}

/** « mardi 16 décembre » à partir de « 2026-12-16 ». */
export function jourEnLettres(date: string): string {
  return JOUR.format(new Date(date + 'T00:00:00Z'));
}

/** « 10:00 – 12:00 », « avant 12:00 », « après 10:00 » ou null. */
export function creneau(debut: string | null, fin: string | null): string | null {
  const h = (t: string | null) => (t ? t.substring(0, 5) : '');
  if (debut && fin) return `${h(debut)} – ${h(fin)}`;
  if (fin) return `avant ${h(fin)}`;
  if (debut) return `après ${h(debut)}`;
  return null;
}

/** Phrase principale de la page, selon l'avancement. */
export function titre(s: SuiviClient): string {
  switch (s.etat) {
    case 'LIVREE':
      return `Livrée à ${heureParis(s.livreeLe)}`;
    case 'NON_LIVREE':
      return 'Livraison non effectuée';
    case 'ANNULEE':
      return 'Livraison annulée';
    case 'EN_ROUTE':
      if (s.arretsAvant === 0 && s.heureEstimee
          && new Date(s.heureEstimee).getTime() - new Date(s.misAJourLe).getTime() <= IMMINENT_MS) {
        return "Votre livreur arrive d'un instant à l'autre";
      }
      return 'Votre livreur est en route';
    default:
      return 'Livraison prévue';
  }
}

export function detailAttente(s: SuiviClient): string | null {
  if (s.etat !== 'EN_ROUTE') return null;
  if (s.arretsAvant === 0) return 'Vous êtes sa prochaine livraison.';
  return s.arretsAvant === 1
    ? 'Encore 1 livraison avant la vôtre.'
    : `Encore ${s.arretsAvant} livraisons avant la vôtre.`;
}

export const MESSAGES_ECHEC: Record<string, string | undefined> = {
  CLIENT_ABSENT: "Le livreur n'a trouvé personne pour recevoir la livraison. Nous allons vous recontacter.",
  ADRESSE_INTROUVABLE: "Le livreur n'a pas trouvé l'adresse. Contactez-nous pour la préciser.",
  REFUS: 'La livraison a été refusée.',
};

@Component({
  selector: 'app-ma-livraison',
  templateUrl: './ma-livraison.html',
  styleUrl: './ma-livraison.scss',
})
export class MaLivraison {
  private readonly api = inject(Api);

  /** Lu dans l'adresse /ma-livraison/:jeton. */
  readonly jeton = input.required<string>();

  protected readonly suivi = signal<SuiviClient | null>(null);
  protected readonly introuvable = signal(false);
  protected readonly erreur = signal(false);

  protected readonly enAttente = computed(() => ['PREVUE', 'EN_ROUTE'].includes(this.suivi()?.etat ?? ''));
  protected readonly heure = heureParis;
  protected readonly jour = jourEnLettres;
  protected readonly creneau = creneau;
  protected readonly titre = titre;
  protected readonly detailAttente = detailAttente;
  protected readonly messagesEchec = MESSAGES_ECHEC;

  constructor() {
    effect(() => {
      const jeton = this.jeton();
      untracked(() => this.charger(jeton));
    });
    const minuterie = setInterval(() => {
      if (this.enAttente()) this.charger(this.jeton());
    }, ACTUALISATION_MS);
    inject(DestroyRef).onDestroy(() => clearInterval(minuterie));
  }

  protected charger(jeton: string): void {
    this.api.suiviClient(jeton).subscribe({
      next: (s) => {
        this.suivi.set(s);
        this.erreur.set(false);
      },
      error: (e: HttpErrorResponse) => {
        if (e.status === 404) this.introuvable.set(true);
        else this.erreur.set(true);
      },
    });
  }
}
