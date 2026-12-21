import { InjectionToken } from '@angular/core';
import * as L from 'leaflet';

import { heure, heureDe } from '../../core/api';
import { LIBELLES_ARRET } from '../../core/libelles';
import { ArretSuivi, SuiviDuJour, TourneeSuivie } from '../../core/modeles';

/** Couleur de chaque tournée, dans l'ordre de la liste. */
export const COULEURS_TOURNEES = ['#2563eb', '#db2777', '#059669', '#d97706', '#7c3aed', '#0891b2', '#65a30d', '#9f1239'];

export function couleurTournee(index: number): string {
  return COULEURS_TOURNEES[index % COULEURS_TOURNEES.length];
}

/** Au-delà, la position du chauffeur est jugée ancienne (téléphone éteint, hors réseau…). */
export const POSITION_ANCIENNE_MS = 10 * 60_000;

/** Ce que la page attend de la carte ; remplacé par une doublure dans les tests. */
export interface CarteSuivi {
  /** Redessine tout ; [recadrer] ajuste le zoom pour tout montrer. */
  afficher(suivi: SuiviDuJour, recadrer: boolean): void;
  /** Zoome sur une tournée (ses arrêts et la position de son chauffeur). */
  centrerSur(tourneeId: string): void;
  /** Centre la carte sur un arrêt et montre son infobulle. */
  montrerArret(arretId: string): void;
  detruire(): void;
}

/** Crée la carte dans [element] ; [quandArretChoisi] est appelé au clic sur un arrêt. */
export type FabriqueCarte = (element: HTMLElement, quandArretChoisi: (arretId: string) => void) => CarteSuivi;

export const FABRIQUE_CARTE = new InjectionToken<FabriqueCarte>('FABRIQUE_CARTE', {
  providedIn: 'root',
  factory: () => (element, quandArretChoisi) => new CarteLeaflet(element, quandArretChoisi),
});

const LYON: L.LatLngTuple = [45.764, 4.8357];

/** Carte Leaflet avec le fond OpenStreetMap. */
class CarteLeaflet implements CarteSuivi {
  private readonly carte: L.Map;
  private readonly calque = L.layerGroup();
  private pointsParTournee = new Map<string, L.LatLngTuple[]>();
  private tousLesPoints: L.LatLngTuple[] = [];
  private marquesArrets = new Map<string, L.Marker>();
  /** Leaflet doit être prévenu quand la taille de son cadre change (mise en page, fenêtre). */
  private readonly observateur = new ResizeObserver(() => this.carte.invalidateSize());

  constructor(
    element: HTMLElement,
    private readonly quandArretChoisi: (arretId: string) => void,
  ) {
    this.carte = L.map(element, { zoomControl: true }).setView(LYON, 12);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      // nginx envoie Referrer-Policy: no-referrer (le lien de suivi porte un jeton), or
      // OpenStreetMap refuse (403) les tuiles sans Referer : on n'envoie que l'origine du site
      referrerPolicy: 'strict-origin',
      attribution: '&copy; contributeurs <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    }).addTo(this.carte);
    this.calque.addTo(this.carte);
    this.observateur.observe(element);
  }

  afficher(suivi: SuiviDuJour, recadrer: boolean): void {
    this.calque.clearLayers();
    this.pointsParTournee = new Map();
    this.marquesArrets = new Map();
    this.tousLesPoints = [];

    const depot: L.LatLngTuple | null = suivi.depot ? [suivi.depot.latitude, suivi.depot.longitude] : null;
    if (depot && suivi.depot) {
      L.marker(depot, { icon: icone('marque-depot', 'D'), zIndexOffset: -100 })
        .bindTooltip(texte(['Dépôt', suivi.depot.libelle]))
        .addTo(this.calque);
      this.tousLesPoints.push(depot);
    }

    suivi.tournees.forEach((tournee, index) => {
      const couleur = couleurTournee(index);
      const arrets = [...tournee.arrets]
        .sort((a, b) => a.rang - b.rang)
        .filter((a) => a.latitude !== null && a.longitude !== null);
      const trace: L.LatLngTuple[] = arrets.map((a) => [a.latitude!, a.longitude!]);

      // Ordre de passage prévu : dépôt → arrêts → dépôt (à vol d'oiseau)
      const ligne = depot ? [depot, ...trace, depot] : trace;
      if (ligne.length > 1) {
        L.polyline(ligne, { color: couleur, weight: 3, opacity: 0.55, dashArray: '6 6' }).addTo(this.calque);
      }
      for (const arret of arrets) {
        const marque = L.marker([arret.latitude!, arret.longitude!], {
          icon: icone(`marque-arret ${classeStatut(arret.statut)}`, String(arret.rang), couleur),
        })
          .bindTooltip(texte(infosArret(arret)))
          .on('click', () => this.quandArretChoisi(arret.id))
          .addTo(this.calque);
        this.marquesArrets.set(arret.id, marque);
      }

      const points = [...trace];
      if (tournee.position) {
        const ici: L.LatLngTuple = [tournee.position.latitude, tournee.position.longitude];
        const ancienne = Date.now() - new Date(tournee.position.horodatage).getTime() > POSITION_ANCIENNE_MS;
        L.marker(ici, {
          icon: icone(`marque-chauffeur${ancienne ? ' ancienne' : ''}`, initiales(tournee.chauffeurNom), couleur),
          zIndexOffset: 1000,
        })
          .bindTooltip(texte(infosChauffeur(tournee)))
          .addTo(this.calque);
        points.push(ici);
        // Une position ancienne ne guide pas le cadrage général (elle reste visible sur la carte)
        if (!ancienne) this.tousLesPoints.push(ici);
      }
      this.pointsParTournee.set(tournee.id, points);
      this.tousLesPoints.push(...trace);
    });

    if (recadrer) {
      this.cadrer(this.tousLesPoints);
    }
  }

  centrerSur(tourneeId: string): void {
    this.cadrer(this.pointsParTournee.get(tourneeId) ?? []);
  }

  montrerArret(arretId: string): void {
    const marque = this.marquesArrets.get(arretId);
    if (marque) {
      this.carte.setView(marque.getLatLng(), Math.max(this.carte.getZoom(), 15));
      marque.openTooltip();
    }
  }

  detruire(): void {
    this.observateur.disconnect();
    this.carte.remove();
  }

  private cadrer(points: L.LatLngTuple[]): void {
    if (points.length === 1) {
      this.carte.setView(points[0], 14);
    } else if (points.length > 1) {
      this.carte.fitBounds(L.latLngBounds(points), { padding: [40, 40], maxZoom: 16 });
    }
  }
}

function icone(classe: string, contenu: string, couleur?: string): L.DivIcon {
  const element = document.createElement('div');
  element.className = classe;
  element.textContent = contenu;
  if (couleur) {
    element.style.setProperty('--couleur', couleur);
  }
  const taille = classe.startsWith('marque-chauffeur') ? 34 : 24;
  return L.divIcon({ html: element, className: '', iconSize: [taille, taille], iconAnchor: [taille / 2, taille / 2] });
}

/** Infobulle construite en texte (pas de HTML venant des données). */
function texte(lignes: string[]): HTMLElement {
  const bloc = document.createElement('div');
  lignes.forEach((ligne, i) => {
    const element = document.createElement(i === 0 ? 'strong' : 'div');
    element.textContent = ligne;
    bloc.appendChild(element);
  });
  return bloc;
}

function classeStatut(statut: string): string {
  return { LIVRE: 'livre', ECHEC: 'echec', ANNULE: 'annule' }[statut] ?? 'a-faire';
}

export function infosArret(arret: ArretSuivi): string[] {
  const lignes = [`${arret.rang}. ${arret.clientNom}`, arret.adresse, LIBELLES_ARRET[arret.statut] ?? arret.statut];
  if (arret.livreLe) {
    lignes[2] += ` à ${heureDe(arret.livreLe)}`;
  } else if (arret.eta) {
    lignes.push(`Prévu à ${heureDe(arret.eta)}`);
  }
  if (arret.debutCreneau || arret.finCreneau) {
    lignes.push(`Créneau ${heure(arret.debutCreneau) || '…'} – ${heure(arret.finCreneau) || '…'}`);
  }
  return lignes;
}

function infosChauffeur(tournee: TourneeSuivie): string[] {
  const lignes = [tournee.chauffeurNom];
  if (tournee.immatriculation) lignes.push(tournee.immatriculation);
  lignes.push(`${tournee.progression} arrêts terminés`);
  if (tournee.position) lignes.push(`Position ${fraicheur(tournee.position.horodatage)}`);
  return lignes;
}

export function initiales(nom: string): string {
  return nom
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((mot) => mot[0].toUpperCase())
    .join('');
}

/** « à l'instant », « il y a 4 min », « il y a 2 h », « le 12/12 à 18:05 ». */
export function fraicheur(horodatage: string, maintenant = Date.now()): string {
  const ecart = Math.max(0, maintenant - new Date(horodatage).getTime());
  const minutes = Math.floor(ecart / 60_000);
  if (minutes < 1) return "à l'instant";
  if (minutes < 60) return `il y a ${minutes} min`;
  if (minutes < 12 * 60) return `il y a ${Math.floor(minutes / 60)} h`;
  const date = new Intl.DateTimeFormat('fr-FR', { timeZone: 'Europe/Paris', day: '2-digit', month: '2-digit' }).format(
    new Date(horodatage),
  );
  return `le ${date} à ${heureDe(horodatage)}`;
}
