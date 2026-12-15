import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { Suivi } from './suivi';
import { CarteSuivi, FABRIQUE_CARTE, fraicheur, infosArret, initiales } from './carte-suivi';
import { distanceMetres } from './fiche-arret';
import { aujourdhui } from '../../core/api';
import { ArretSuivi, DetailArret, SuiviDuJour } from '../../core/modeles';

const arret = (rang: number, statut: string, nom: string, coords = true): ArretSuivi => ({
  id: `a${rang}`,
  rang,
  clientNom: nom,
  adresse: `${rang} rue de Lyon`,
  statut,
  debutCreneau: null,
  finCreneau: '11:00:00',
  eta: '2026-12-15T09:30:00Z',
  livreLe: statut === 'LIVRE' ? '2026-12-15T08:42:00Z' : null,
  latitude: coords ? 45.76 : null,
  longitude: coords ? 4.83 : null,
});

const suivi = (): SuiviDuJour => ({
  date: aujourdhui(),
  depot: { libelle: 'Place Bellecour, Lyon', latitude: 45.7578, longitude: 4.832 },
  tournees: [
    {
      id: 't1',
      chauffeurId: 'c1',
      chauffeurNom: 'Karim Démo',
      immatriculation: 'AB-123-CD',
      statut: 'EN_COURS',
      progression: '2/3',
      position: { latitude: 45.76, longitude: 4.83, precisionMetres: 8, horodatage: new Date().toISOString() },
      arrets: [arret(2, 'ECHEC', 'Brasserie'), arret(1, 'LIVRE', 'Café'), arret(3, 'PLANIFIE', 'Boulangerie', false)],
    },
    {
      id: 't2',
      chauffeurId: 'c2',
      chauffeurNom: 'Léa Martin',
      immatriculation: null,
      statut: 'PUBLIEE',
      progression: '0/1',
      position: null,
      arrets: [arret(1, 'PLANIFIE', 'Pharmacie')],
    },
  ],
});

/** Doublure de la carte Leaflet : on note ce que la page lui demande. */
class CarteDoublure implements CarteSuivi {
  affichages: { suivi: SuiviDuJour; recadrer: boolean }[] = [];
  centrages: string[] = [];
  arretsMontres: string[] = [];
  detruite = false;
  /** Simule le clic sur un marqueur d'arrêt. */
  clicArret: (id: string) => void = () => {};
  afficher(s: SuiviDuJour, recadrer: boolean) {
    this.affichages.push({ suivi: s, recadrer });
  }
  centrerSur(id: string) {
    this.centrages.push(id);
  }
  montrerArret(id: string) {
    this.arretsMontres.push(id);
  }
  detruire() {
    this.detruite = true;
  }
}

describe('Suivi', () => {
  let http: HttpTestingController;
  let carte: CarteDoublure;

  beforeEach(async () => {
    carte = new CarteDoublure();
    await TestBed.configureTestingModule({
      imports: [Suivi],
      providers: [provideHttpClient(), provideHttpClientTesting(), {
          provide: FABRIQUE_CARTE,
          useValue: (_: HTMLElement, clic: (id: string) => void) => {
            carte.clicArret = clic;
            return carte;
          },
        },],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function ouvrir(reponse: SuiviDuJour = suivi()) {
    const fixture = TestBed.createComponent(Suivi);
    await fixture.whenStable();
    http.expectOne(`/api/suivi?date=${aujourdhui()}`).flush(reponse);
    await fixture.whenStable();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  it('liste les tournées du jour avec leur avancement et les place sur la carte', async () => {
    const { page } = await ouvrir();

    const tournees = Array.from(page.querySelectorAll('button.tournee')).map((b) => b.textContent ?? '');
    expect(tournees[0]).toContain('Karim Démo');
    expect(tournees[0]).toContain('AB-123-CD');
    expect(tournees[0]).toContain('2/3');
    expect(tournees[0]).toContain('1 échec(s)');
    expect(tournees[0]).toContain('Prochain : 3. Boulangerie');
    expect(tournees[0]).toContain("Position à l'instant");
    expect(tournees[1]).toContain('Aucune position ce jour-là');
    expect(page.querySelector('.resume')?.textContent).toContain('1/4');
    expect(page.textContent).toContain('1 arrêt(s) sans position');

    expect(carte.affichages).toHaveLength(1);
    expect(carte.affichages[0].recadrer).toBe(true);
  });

  it("zoome sur la tournée choisie, et l'actualisation ne recadre plus la carte", async () => {
    const { fixture, page } = await ouvrir();

    (page.querySelectorAll('button.tournee')[1] as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(carte.centrages).toEqual(['t2']);
    expect(page.querySelector('button.tournee.choisie')?.textContent).toContain('Léa Martin');

    (Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === 'Actualiser') as HTMLButtonElement).click();
    http.expectOne(`/api/suivi?date=${aujourdhui()}`).flush(suivi());
    await fixture.whenStable();
    expect(carte.affichages.at(-1)?.recadrer).toBe(false);
    expect(page.querySelector('button.tournee.choisie')).not.toBeNull();
  });

  it('indique quand il n’y a aucune tournée', async () => {
    const { page } = await ouvrir({ date: aujourdhui(), depot: null, tournees: [] });
    expect(page.querySelector('.vide')?.textContent).toContain('Aucune tournée ce jour-là');
  });

  it("affiche l'erreur du serveur", async () => {
    const fixture = TestBed.createComponent(Suivi);
    await fixture.whenStable();
    http
      .expectOne(`/api/suivi?date=${aujourdhui()}`)
      .flush({ detail: 'Accès refusé' }, { status: 403, statusText: 'Forbidden' });
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).querySelector('.alerte.erreur')).not.toBeNull();
  });

  it('libère la carte en quittant la page', async () => {
    const { fixture } = await ouvrir();
    fixture.destroy();
    expect(carte.detruite).toBe(true);
  });
});

describe('Fiche d’un arrêt', () => {
  let http: HttpTestingController;
  let carte: CarteDoublure;

  beforeEach(async () => {
    carte = new CarteDoublure();
    URL.createObjectURL = vi.fn(() => 'blob:photo-test');
    URL.revokeObjectURL = vi.fn();
    await TestBed.configureTestingModule({
      imports: [Suivi],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: FABRIQUE_CARTE,
          useValue: (_: HTMLElement, clic: (id: string) => void) => {
            carte.clicArret = clic;
            return carte;
          },
        },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  const detail = (surcharge: Partial<DetailArret>): DetailArret => ({
    id: 'a1',
    tourneeId: 't1',
    rang: 1,
    clientNom: 'Café',
    adresse: '1 rue de Lyon',
    statut: 'LIVRE',
    debutCreneau: null,
    finCreneau: '11:00:00',
    eta: '2026-12-15T09:30:00Z',
    livraison: null,
    incident: null,
    ...surcharge,
  });

  async function ouvrir() {
    const fixture = TestBed.createComponent(Suivi);
    await fixture.whenStable();
    http.expectOne(`/api/suivi?date=${aujourdhui()}`).flush(suivi());
    await fixture.whenStable();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  it('la tournée choisie liste ses arrêts ; un clic ouvre la preuve de livraison avec la photo', async () => {
    const { fixture, page } = await ouvrir();
    (page.querySelector('button.tournee') as HTMLButtonElement).click();
    await fixture.whenStable();
    const arrets = Array.from(page.querySelectorAll('button.arret')).map((b) => b.textContent?.replace(/\s+/g, ' ').trim());
    expect(arrets).toEqual(['1Café Livré 09:42', '2Brasserie Échec', '3Boulangerie Planifié']);

    (page.querySelector('button.arret') as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(carte.arretsMontres).toEqual(['a1']);
    http.expectOne('/api/arrets/a1').flush(
      detail({
        livraison: {
          horodatage: '2026-12-15T08:42:00Z',
          nomReceptionnaire: 'Paul',
          commentaire: "Laissé à l'accueil",
          // ≈ 45 m au nord de l'adresse (45.76, 4.83)
          latitude: 45.7604,
          longitude: 4.83,
          photo: true,
          signature: false,
        },
      }),
    );
    await fixture.whenStable();
    http.expectOne('/api/arrets/a1/photo').flush(new Blob(['jpeg'], { type: 'image/jpeg' }));
    await fixture.whenStable();

    const fiche = page.querySelector('app-fiche-arret') as HTMLElement;
    expect(fiche.textContent).toContain('1. Café');
    expect(fiche.textContent).toContain('Paul');
    expect(fiche.textContent).toContain("Laissé à l'accueil");
    expect(fiche.textContent).toContain("Validé à 44 m de l'adresse");
    expect(fiche.textContent).not.toContain('à vérifier');
    expect(fiche.querySelector('img')?.getAttribute('src')).toBe('blob:photo-test');

    (Array.from(fiche.querySelectorAll('button')).find((b) => b.textContent?.includes('Retour')) as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(page.querySelector('app-fiche-arret')).toBeNull();
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:photo-test');
  });

  it('un clic sur un arrêt de la carte ouvre l’incident signalé', async () => {
    const { fixture, page } = await ouvrir();
    carte.clicArret('a2');
    await fixture.whenStable();
    http.expectOne('/api/arrets/a2').flush(
      detail({
        id: 'a2',
        rang: 2,
        clientNom: 'Brasserie',
        statut: 'ECHEC',
        incident: { type: 'CLIENT_ABSENT', commentaire: 'Avis de passage laissé', horodatage: '2026-12-15T09:05:00Z' },
      }),
    );
    await fixture.whenStable();

    const fiche = page.querySelector('app-fiche-arret') as HTMLElement;
    expect(fiche.textContent).toContain('Client absent');
    expect(fiche.textContent).toContain('Avis de passage laissé');
    expect(fiche.textContent).toContain('10:05');
    expect(carte.arretsMontres).toEqual(['a2']);
    expect(page.querySelector('button.tournee')).toBeNull(); // la fiche remplace la liste
  });

  it('signale une validation loin de l’adresse du client', async () => {
    const { fixture, page } = await ouvrir();
    carte.clicArret('a1');
    await fixture.whenStable();
    http.expectOne('/api/arrets/a1').flush(
      detail({
        livraison: {
          horodatage: '2026-12-15T08:42:00Z',
          nomReceptionnaire: null,
          commentaire: null,
          latitude: 45.7778,
          longitude: 4.83,
          photo: false,
          signature: false,
        },
      }),
    );
    await fixture.whenStable();
    expect(page.querySelector('.suspect')?.textContent).toContain("Validé à 2,0 km de l'adresse");
    expect(page.querySelector('.suspect')?.textContent).toContain('à vérifier');
  });
});

describe('Textes de la carte', () => {
  it('distance entre deux points', () => {
    // Bellecour → Terreaux : environ 1,1 km
    expect(Math.round(distanceMetres(45.7578, 4.832, 45.7676, 4.8344) / 100) * 100).toBe(1100);
  });

  it('âge de la dernière position', () => {
    const maintenant = Date.parse('2026-12-15T10:00:00Z');
    expect(fraicheur('2026-12-15T09:59:40Z', maintenant)).toBe("à l'instant");
    expect(fraicheur('2026-12-15T09:56:00Z', maintenant)).toBe('il y a 4 min');
    expect(fraicheur('2026-12-15T07:30:00Z', maintenant)).toBe('il y a 2 h');
    expect(fraicheur('2026-12-14T17:05:00Z', maintenant)).toBe('le 14/12 à 18:05');
  });

  it('initiales du chauffeur', () => {
    expect(initiales('Karim Démo')).toBe('KD');
    expect(initiales('  léa  ')).toBe('L');
  });

  it("infobulle d'un arrêt livré", () => {
    expect(infosArret(arret(1, 'LIVRE', 'Café'))).toEqual(['1. Café', '1 rue de Lyon', 'Livré à 09:42', 'Créneau … – 11:00']);
  });
});
