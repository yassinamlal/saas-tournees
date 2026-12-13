import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';

import { Api, aujourdhui, heure, messageErreur } from '../../core/api';
import { Chauffeur, Commande, Tournee, Vehicule } from '../../core/modeles';
import { LIBELLES_ARRET, LIBELLES_TOURNEE } from '../../core/libelles';

@Component({
  selector: 'app-tournees',
  imports: [FormsModule],
  templateUrl: './tournees.html',
  styleUrl: './tournees.scss',
})
export class Tournees {
  private readonly api = inject(Api);

  protected readonly date = signal(aujourdhui());
  protected readonly chauffeurs = signal<Chauffeur[]>([]);
  protected readonly vehicules = signal<Vehicule[]>([]);
  protected readonly aPlanifier = signal<Commande[]>([]);
  protected readonly tournees = signal<Tournee[]>([]);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);

  /** Commandes choisies, dans l'ordre des arrêts. */
  protected readonly selection = signal<Commande[]>([]);
  protected chauffeurId = '';
  /** Vide : tournée sans véhicule. */
  protected vehiculeId = '';
  protected readonly envoi = signal(false);
  protected readonly message = signal<string | null>(null);

  protected readonly disponibles = computed(() => {
    const choisies = new Set(this.selection().map((c) => c.id));
    return this.aPlanifier().filter((c) => !choisies.has(c.id));
  });

  protected readonly heure = heure;
  protected readonly statutsArret = LIBELLES_ARRET;
  protected readonly statutsTournee = LIBELLES_TOURNEE;

  constructor() {
    this.charger();
  }

  protected changerDate(date: string): void {
    if (date) {
      this.date.set(date);
      this.message.set(null);
      this.charger();
    }
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.selection.set([]);
    forkJoin({
      chauffeurs: this.api.chauffeurs(),
      vehicules: this.api.vehicules(),
      commandes: this.api.commandes(this.date()),
      tournees: this.api.tournees(this.date()),
    }).subscribe({
      next: ({ chauffeurs, vehicules, commandes, tournees }) => {
        this.chauffeurs.set(chauffeurs);
        this.vehicules.set(vehicules);
        this.aPlanifier.set(commandes.filter((c) => c.statut === 'A_PLANIFIER'));
        this.tournees.set(tournees);
        if (!this.chauffeurId && chauffeurs.length > 0) {
          this.chauffeurId = chauffeurs[0].id;
        }
        // Véhicule supprimé entre-temps : on revient au premier de la liste
        if (!vehicules.some((v) => v.id === this.vehiculeId)) {
          this.vehiculeId = vehicules[0]?.id ?? '';
        }
        this.chargement.set(false);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.chargement.set(false);
      },
    });
  }

  protected ajouter(c: Commande): void {
    this.selection.update((s) => [...s, c]);
  }

  protected ajouterTout(): void {
    this.selection.update((s) => [...s, ...this.disponibles()]);
  }

  protected retirer(c: Commande): void {
    this.selection.update((s) => s.filter((x) => x.id !== c.id));
  }

  protected deplacer(index: number, sens: -1 | 1): void {
    this.selection.update((s) => {
      const cible = index + sens;
      if (cible < 0 || cible >= s.length) return s;
      const copie = [...s];
      [copie[index], copie[cible]] = [copie[cible], copie[index]];
      return copie;
    });
  }

  protected nomChauffeur(id: string): string {
    return this.chauffeurs().find((c) => c.id === id)?.nom ?? 'Chauffeur inconnu';
  }

  protected libelleVehicule(v: Vehicule): string {
    return `${v.immatriculation} (${v.capaciteKg} kg)`;
  }

  protected immatriculation(id: string | null): string | null {
    if (!id) return null;
    return this.vehicules().find((v) => v.id === id)?.immatriculation ?? 'Véhicule inconnu';
  }

  protected creer(): void {
    if (!this.chauffeurId || this.selection().length === 0) {
      return;
    }
    this.envoi.set(true);
    this.erreur.set(null);
    this.api
      .creerTournee({
        date: this.date(),
        chauffeurId: this.chauffeurId,
        vehiculeId: this.vehiculeId || null,
        commandeIds: this.selection().map((c) => c.id),
      })
      .subscribe({
        next: (t) => {
          this.envoi.set(false);
          this.message.set(
            `Tournée créée pour ${this.nomChauffeur(t.chauffeurId)} : ${t.arrets.length} arrêt(s). Le chauffeur la voit dans son application.`,
          );
          this.charger();
        },
        error: (e) => {
          this.envoi.set(false);
          this.erreur.set(messageErreur(e));
        },
      });
  }
}
