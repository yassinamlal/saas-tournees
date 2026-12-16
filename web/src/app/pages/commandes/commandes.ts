import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { Api, aujourdhui, heure, messageErreur, EMAIL_VALIDE, telephoneValide } from '../../core/api';
import { Commande, CreerCommande } from '../../core/modeles';
import { LIBELLES_SOURCE, LIBELLES_STATUT } from '../../core/libelles';

@Component({
  selector: 'app-commandes',
  imports: [FormsModule, RouterLink],
  templateUrl: './commandes.html',
  styleUrl: './commandes.scss',
})
export class Commandes {
  private readonly api = inject(Api);

  protected readonly date = signal(aujourdhui());
  protected readonly commandes = signal<Commande[]>([]);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected readonly formulaireOuvert = signal(false);
  protected readonly envoi = signal(false);
  protected readonly erreurFormulaire = signal<string | null>(null);
  protected nouvelle: CreerCommande = this.commandeVide();

  protected readonly heure = heure;
  protected readonly statuts = LIBELLES_STATUT;
  protected readonly sources = LIBELLES_SOURCE;

  constructor() {
    this.charger();
  }

  protected changerDate(date: string): void {
    if (date) {
      this.date.set(date);
      this.charger();
    }
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.commandes(this.date()).subscribe({
      next: (liste) => {
        this.commandes.set(liste);
        this.chargement.set(false);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.chargement.set(false);
      },
    });
  }

  protected ouvrirFormulaire(): void {
    this.nouvelle = this.commandeVide();
    this.erreurFormulaire.set(null);
    this.formulaireOuvert.set(true);
  }

  protected creer(): void {
    const c = this.nouvelle;
    if (c.clientEmail?.trim() && !EMAIL_VALIDE.test(c.clientEmail.trim())) {
      this.erreurFormulaire.set("L'adresse e-mail du client n'est pas valide");
      return;
    }
    if (c.clientTelephone?.trim() && !telephoneValide(c.clientTelephone)) {
      this.erreurFormulaire.set("Le numéro de portable du client n'est pas valide");
      return;
    }
    if (c.debutCreneau && c.finCreneau && c.debutCreneau >= c.finCreneau) {
      this.erreurFormulaire.set('Le début du créneau doit être avant la fin');
      return;
    }
    this.envoi.set(true);
    this.erreurFormulaire.set(null);
    this.api
      .creerCommande({
        ...c,
        debutCreneau: c.debutCreneau || null,
        finCreneau: c.finCreneau || null,
        notes: c.notes?.trim() || null,
        clientEmail: c.clientEmail?.trim() || null,
        clientTelephone: c.clientTelephone?.trim() || null,
      })
      .subscribe({
        next: (creee) => {
          this.envoi.set(false);
          this.formulaireOuvert.set(false);
          // Affiche le jour de la commande créée
          this.changerDate(creee.dateLivraison);
        },
        error: (e) => {
          this.envoi.set(false);
          this.erreurFormulaire.set(messageErreur(e));
        },
      });
  }

  private commandeVide(): CreerCommande {
    return { clientNom: '', adresse: '', dateLivraison: this.date(), debutCreneau: '', finCreneau: '', notes: '', clientEmail: '', clientTelephone: '' };
  }
}
