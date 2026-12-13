import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable } from 'rxjs';

import { Api, messageErreur } from '../../core/api';
import { EnregistrerVehicule, Vehicule } from '../../core/modeles';

/** Véhicules de l'entreprise : ajout, modification de l'immatriculation ou de la capacité, suppression. */
@Component({
  selector: 'app-vehicules',
  imports: [FormsModule],
  templateUrl: './vehicules.html',
  styleUrl: './vehicules.scss',
})
export class Vehicules {
  private readonly api = inject(Api);

  protected readonly vehicules = signal<Vehicule[]>([]);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly envoi = signal(false);

  /** Formulaire du haut : ajout. */
  protected nouveau: EnregistrerVehicule = { immatriculation: '', capaciteKg: null };

  /** Véhicule en cours de modification dans le tableau, et ses valeurs modifiées. */
  protected readonly enModification = signal<string | null>(null);
  protected modification: EnregistrerVehicule = { immatriculation: '', capaciteKg: null };

  constructor() {
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.api.vehicules().subscribe({
      next: (liste) => {
        this.vehicules.set(liste);
        this.chargement.set(false);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.chargement.set(false);
      },
    });
  }

  protected ajouter(): void {
    this.envoyer(this.api.creerVehicule(this.nettoyer(this.nouveau)), (v) => {
      this.nouveau = { immatriculation: '', capaciteKg: null };
      return `Véhicule ${v.immatriculation} ajouté.`;
    });
  }

  protected modifier(v: Vehicule): void {
    this.enModification.set(v.id);
    this.modification = { immatriculation: v.immatriculation, capaciteKg: v.capaciteKg };
    this.erreur.set(null);
  }

  protected enregistrer(id: string): void {
    this.envoyer(this.api.modifierVehicule(id, this.nettoyer(this.modification)), (v) => {
      this.enModification.set(null);
      return `Véhicule ${v.immatriculation} modifié.`;
    });
  }

  protected supprimer(v: Vehicule): void {
    if (!confirm(`Supprimer le véhicule ${v.immatriculation} ?`)) {
      return;
    }
    this.envoyer(this.api.supprimerVehicule(v.id), () => `Véhicule ${v.immatriculation} supprimé.`);
  }

  private nettoyer(v: EnregistrerVehicule): EnregistrerVehicule {
    return { immatriculation: v.immatriculation.trim(), capaciteKg: v.capaciteKg || null };
  }

  private envoyer<T>(appel: Observable<T>, succes: (resultat: T) => string): void {
    this.envoi.set(true);
    this.erreur.set(null);
    this.message.set(null);
    appel.subscribe({
      next: (resultat) => {
        this.envoi.set(false);
        this.message.set(succes(resultat));
        this.charger();
      },
      error: (e) => {
        this.envoi.set(false);
        this.erreur.set(messageErreur(e));
      },
    });
  }
}
