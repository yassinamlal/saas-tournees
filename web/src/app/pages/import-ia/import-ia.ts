import { Component, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { Api, EMAIL_VALIDE, heure, messageErreur, telephoneValide } from '../../core/api';
import { CreerCommande, PropositionImportIa, RapportImport } from '../../core/modeles';

/** Une proposition de l'IA, modifiable par le gérant avant confirmation. */
export interface LigneProposee {
  garder: boolean;
  clientNom: string;
  adresse: string;
  dateLivraison: string;
  debutCreneau: string;
  finCreneau: string;
  notes: string;
  clientEmail: string;
  clientTelephone: string;
  alertes: string[];
}

export const TYPES_ACCEPTES = '.pdf,.jpg,.jpeg,.png,.gif,.webp,.txt,.eml';

/** Problème bloquant d'une ligne gardée, ou null si elle peut être créée. */
export function problemeLigne(l: LigneProposee): string | null {
  if (!l.clientNom.trim()) return 'Client manquant';
  if (!l.adresse.trim()) return 'Adresse manquante';
  if (!l.dateLivraison) return 'Date manquante';
  if (l.debutCreneau && l.finCreneau && l.debutCreneau >= l.finCreneau) return 'Créneau incohérent';
  if (l.clientEmail.trim() && !EMAIL_VALIDE.test(l.clientEmail.trim())) return 'E-mail invalide';
  if (l.clientTelephone.trim() && !telephoneValide(l.clientTelephone)) return 'Portable invalide';
  return null;
}

export function versLignes(proposition: PropositionImportIa): LigneProposee[] {
  return proposition.commandes.map((c) => ({
    garder: true,
    clientNom: c.clientNom ?? '',
    adresse: c.adresse ?? '',
    dateLivraison: c.dateLivraison ?? '',
    debutCreneau: heure(c.debutCreneau),
    finCreneau: heure(c.finCreneau),
    notes: c.notes ?? '',
    clientEmail: c.clientEmail ?? '',
    clientTelephone: c.clientTelephone ?? '',
    alertes: c.alertes,
  }));
}

export function versCommande(l: LigneProposee): CreerCommande {
  return {
    clientNom: l.clientNom.trim(),
    adresse: l.adresse.trim(),
    dateLivraison: l.dateLivraison,
    debutCreneau: l.debutCreneau || null,
    finCreneau: l.finCreneau || null,
    notes: l.notes.trim() || null,
    clientEmail: l.clientEmail.trim() || null,
    clientTelephone: l.clientTelephone.trim() || null,
  };
}

@Component({
  selector: 'app-import-ia',
  imports: [FormsModule, RouterLink],
  templateUrl: './import-ia.html',
  styleUrl: './import-ia.scss',
})
export class ImportIa {
  private readonly api = inject(Api);

  protected readonly typesAcceptes = TYPES_ACCEPTES;
  protected readonly probleme = problemeLigne;
  protected readonly emailValide = (email: string) => EMAIL_VALIDE.test(email.trim());
  protected readonly telephoneValide = telephoneValide;

  protected texte = '';
  protected readonly fichier = signal<File | null>(null);
  protected readonly analyse = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected readonly lignes = signal<LigneProposee[] | null>(null);
  protected readonly remarques = signal<string[]>([]);
  /** Incrémenté à chaque modification d'une ligne, pour recalculer les compteurs. */
  private readonly version = signal(0);

  protected readonly confirmation = signal(false);
  protected readonly rapport = signal<RapportImport | null>(null);

  protected readonly gardees = computed(() => {
    this.version();
    return (this.lignes() ?? []).filter((l) => l.garder);
  });
  protected readonly bloquantes = computed(() => this.gardees().filter((l) => problemeLigne(l) !== null).length);

  protected choisir(evenement: Event): void {
    const input = evenement.target as HTMLInputElement;
    this.fichier.set(input.files?.[0] ?? null);
  }

  protected analyser(): void {
    if (!this.texte.trim() && !this.fichier()) {
      return;
    }
    this.analyse.set(true);
    this.erreur.set(null);
    this.lignes.set(null);
    this.rapport.set(null);
    this.api.analyserAvecIa(this.texte, this.fichier()).subscribe({
      next: (proposition) => {
        this.lignes.set(versLignes(proposition));
        this.remarques.set(proposition.remarques);
        this.analyse.set(false);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.analyse.set(false);
      },
    });
  }

  protected modifie(): void {
    this.version.update((v) => v + 1);
  }

  protected confirmer(): void {
    const gardees = this.gardees();
    if (gardees.length === 0 || this.bloquantes() > 0) {
      return;
    }
    this.confirmation.set(true);
    this.erreur.set(null);
    this.api.confirmerImportIa(gardees.map(versCommande)).subscribe({
      next: (rapport) => {
        this.rapport.set(rapport);
        this.lignes.set(null);
        this.remarques.set([]);
        this.texte = '';
        this.fichier.set(null);
        this.confirmation.set(false);
      },
      error: (e: unknown) => {
        if (e instanceof HttpErrorResponse && e.status === 422 && e.error?.erreurs) {
          const r = e.error as RapportImport;
          this.erreur.set(
            r.erreurs.map((err) => `Commande ${err.ligne} (${gardees[err.ligne - 1]?.clientNom}) : ${err.message}`).join(' · '),
          );
        } else {
          this.erreur.set(messageErreur(e));
        }
        this.confirmation.set(false);
      },
    });
  }

  protected recommencer(): void {
    this.lignes.set(null);
    this.remarques.set([]);
    this.rapport.set(null);
    this.erreur.set(null);
  }
}
