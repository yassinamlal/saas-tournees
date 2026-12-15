import { AfterViewInit, Component, ElementRef, OnDestroy, computed, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Api, aujourdhui, heureDe, messageErreur } from '../../core/api';
import { ArretSuivi, SuiviDuJour, TourneeSuivie } from '../../core/modeles';
import { CarteSuivi, FABRIQUE_CARTE, POSITION_ANCIENNE_MS, couleurTournee, fraicheur } from './carte-suivi';
import { FicheArret } from './fiche-arret';
import { LIBELLES_ARRET } from '../../core/libelles';

/** Intervalle d'actualisation : celui de l'envoi des positions par l'app chauffeur. */
export const ACTUALISATION_MS = 30_000;

/** Carte de suivi : où sont les chauffeurs et où en sont leurs tournées. */
@Component({
  selector: 'app-suivi',
  imports: [FormsModule, FicheArret],
  templateUrl: './suivi.html',
  styleUrl: './suivi.scss',
})
export class Suivi implements AfterViewInit, OnDestroy {
  private readonly api = inject(Api);
  private readonly fabriqueCarte = inject(FABRIQUE_CARTE);
  private readonly conteneurCarte = viewChild.required<ElementRef<HTMLElement>>('carte');

  protected readonly date = signal(aujourdhui());
  protected readonly suivi = signal<SuiviDuJour | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly misAJour = signal<Date | null>(null);
  protected readonly selection = signal<string | null>(null);
  /** Arrêt dont la fiche est ouverte à la place de la liste. */
  protected readonly arretOuvert = signal<string | null>(null);

  protected readonly couleur = couleurTournee;
  protected readonly heureDe = heureDe;
  protected readonly libelleArret = (statut: string) => LIBELLES_ARRET[statut] ?? statut;

  protected readonly resume = computed(() => {
    const arrets = (this.suivi()?.tournees ?? []).flatMap((t) => t.arrets);
    return {
      tournees: this.suivi()?.tournees.length ?? 0,
      arrets: arrets.length,
      livres: arrets.filter((a) => a.statut === 'LIVRE').length,
      echecs: arrets.filter((a) => a.statut === 'ECHEC').length,
      horsCarte: arrets.filter((a) => a.latitude === null || a.longitude === null).length,
    };
  });

  private carte: CarteSuivi | null = null;
  private minuterie: ReturnType<typeof setInterval> | null = null;
  /** La carte est recadrée au premier affichage d'une date, pas à chaque actualisation. */
  private recadrerAuProchain = true;

  ngAfterViewInit(): void {
    this.carte = this.fabriqueCarte(this.conteneurCarte().nativeElement, (id) => this.ouvrirArret(id));
    this.charger();
    this.minuterie = setInterval(() => this.charger(), ACTUALISATION_MS);
  }

  ngOnDestroy(): void {
    if (this.minuterie) clearInterval(this.minuterie);
    this.carte?.detruire();
  }

  protected changerDate(date: string): void {
    this.date.set(date);
    this.selection.set(null);
    this.arretOuvert.set(null);
    this.recadrerAuProchain = true;
    this.charger();
  }

  protected charger(): void {
    if (!this.date()) return;
    this.chargement.set(true);
    this.api.suivi(this.date()).subscribe({
      next: (suivi) => {
        this.suivi.set(suivi);
        this.erreur.set(null);
        this.misAJour.set(new Date());
        this.chargement.set(false);
        this.carte?.afficher(suivi, this.recadrerAuProchain);
        this.recadrerAuProchain = false;
        const choisie = this.selection();
        if (choisie && !suivi.tournees.some((t) => t.id === choisie)) this.selection.set(null);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.chargement.set(false);
      },
    });
  }

  protected choisir(tournee: TourneeSuivie): void {
    this.selection.set(tournee.id);
    this.carte?.centrerSur(tournee.id);
  }

  protected ouvrirArret(arretId: string): void {
    this.arretOuvert.set(arretId);
    const tournee = this.suivi()?.tournees.find((t) => t.arrets.some((a) => a.id === arretId));
    if (tournee) this.selection.set(tournee.id);
    this.carte?.montrerArret(arretId);
  }

  protected arretSuivi(arretId: string): ArretSuivi | undefined {
    return this.suivi()
      ?.tournees.flatMap((t) => t.arrets)
      .find((a) => a.id === arretId);
  }

  protected arretsDans(t: TourneeSuivie): ArretSuivi[] {
    return [...t.arrets].sort((a, b) => a.rang - b.rang);
  }

  protected toutVoir(): void {
    this.selection.set(null);
    const suivi = this.suivi();
    if (suivi) this.carte?.afficher(suivi, true);
  }

  protected heureMiseAJour(): string {
    const date = this.misAJour();
    return date ? date.toLocaleTimeString('fr-FR', { timeZone: 'Europe/Paris' }) : '';
  }

  protected termines(t: TourneeSuivie): number {
    return t.arrets.filter((a) => a.statut === 'LIVRE' || a.statut === 'ECHEC' || a.statut === 'ANNULE').length;
  }

  protected echecs(t: TourneeSuivie): number {
    return t.arrets.filter((a) => a.statut === 'ECHEC').length;
  }

  protected pourcentage(t: TourneeSuivie): number {
    return t.arrets.length ? Math.round((100 * this.termines(t)) / t.arrets.length) : 0;
  }

  protected prochain(t: TourneeSuivie): ArretSuivi | undefined {
    return [...t.arrets]
      .sort((a, b) => a.rang - b.rang)
      .find((a) => a.statut === 'PLANIFIE' || a.statut === 'EN_ROUTE');
  }

  protected positionTexte(t: TourneeSuivie): string {
    return t.position ? `Position ${fraicheur(t.position.horodatage)}` : 'Aucune position ce jour-là';
  }

  protected positionAncienne(t: TourneeSuivie): boolean {
    return !t.position || Date.now() - new Date(t.position.horodatage).getTime() > POSITION_ANCIENNE_MS;
  }
}
