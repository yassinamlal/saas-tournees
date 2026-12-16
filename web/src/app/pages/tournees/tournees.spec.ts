import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { Tournees } from './tournees';
import { Commande, PropositionTournees, Tournee } from '../../core/modeles';

const bouton = (page: HTMLElement, texte: string) =>
  Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.includes(texte)) as HTMLButtonElement;

describe('Tournées : choix du véhicule', () => {
  const commande: Commande = {
    id: 'c1',
    clientId: 'cl1',
    clientNom: 'Restaurant Le Midi',
    adresse: '12 rue de la Paix',
    dateLivraison: '2032-05-10',
    debutCreneau: null,
    finCreneau: null,
    statut: 'A_PLANIFIER',
    source: 'MANUELLE',
    notes: null,
    clientEmail: null,
    clientTelephone: null,
  };

  const tourneeExistante: Tournee = {
    id: 't0',
    date: '2032-05-10',
    chauffeurId: 'ch1',
    vehiculeId: 'v2',
    statut: 'PUBLIEE',
    progression: '0/1',
    arrets: [],
  };

  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Tournees],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function ouvrirEcran() {
    const fixture = TestBed.createComponent(Tournees);
    http.expectOne('/api/chauffeurs').flush([{ id: 'ch1', nom: 'Karim Démo', telephone: null }]);
    http.expectOne('/api/vehicules').flush([
      { id: 'v1', immatriculation: 'AB-123-CD', capaciteKg: 1200 },
      { id: 'v2', immatriculation: 'EF-456-GH', capaciteKg: 3500 },
    ]);
    http.expectOne((r) => r.url === '/api/commandes').flush([commande]);
    http.expectOne((r) => r.url === '/api/tournees').flush([tourneeExistante]);
    await fixture.whenStable();
    fixture.detectChanges();
    await fixture.whenStable();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  function selecteurVehicule(page: HTMLElement): HTMLSelectElement {
    const label = [...page.querySelectorAll('label')].find((l) =>
      l.textContent?.includes('Véhicule'),
    );
    return label!.querySelector('select') as HTMLSelectElement;
  }

  it("propose les véhicules de l'entreprise, le premier par défaut", async () => {
    const { page } = await ouvrirEcran();
    const select = selecteurVehicule(page);
    expect([...select.options].map((o) => o.textContent?.trim())).toEqual([
      'AB-123-CD (1200 kg)',
      'EF-456-GH (3500 kg)',
      'Sans véhicule',
    ]);
    expect(select.value).toBe('v1');
  });

  it("affiche l'immatriculation des tournées du jour", async () => {
    const { page } = await ouvrirEcran();
    expect(page.textContent).toContain('EF-456-GH');
  });

  it('envoie le véhicule choisi à la création de la tournée', async () => {
    const { fixture, page } = await ouvrirEcran();
    const select = selecteurVehicule(page);
    select.value = 'v2';
    select.dispatchEvent(new Event('change'));
    bouton(page, 'Ajouter →').click();
    fixture.detectChanges();
    await fixture.whenStable();

    bouton(page, 'Créer la tournée').click();
    const requete = http.expectOne((r) => r.method === 'POST' && r.url === '/api/tournees');
    expect(requete.request.body).toMatchObject({
      chauffeurId: 'ch1',
      vehiculeId: 'v2',
      commandeIds: ['c1'],
    });
  });

  it('envoie null quand « Sans véhicule » est choisi', async () => {
    const { fixture, page } = await ouvrirEcran();
    const select = selecteurVehicule(page);
    select.value = '';
    select.dispatchEvent(new Event('change'));
    bouton(page, 'Ajouter →').click();
    fixture.detectChanges();
    await fixture.whenStable();

    bouton(page, 'Créer la tournée').click();
    const requete = http.expectOne((r) => r.method === 'POST' && r.url === '/api/tournees');
    expect(requete.request.body.vehiculeId).toBeNull();
  });
});

describe('Tournées : optimisation', () => {
  const commande = {
    id: 'c1',
    clientId: 'k1',
    clientNom: 'Café du Port',
    adresse: '8 quai Rambaud, Lyon',
    dateLivraison: '2033-01-10',
    debutCreneau: null,
    finCreneau: '09:00:00',
    statut: 'A_PLANIFIER',
    source: 'MANUELLE',
    notes: null,
  };

  const proposition: PropositionTournees = {
    date: '2033-01-10',
    tournees: [
      {
        chauffeurId: 'ch1',
        chauffeurNom: 'Karim Démo',
        vehiculeId: 'v1',
        immatriculation: 'AB-123-CD',
        depart: '07:00:00',
        retour: '08:40:00',
        distanceKm: 12.4,
        conduiteMinutes: 75,
        arrets: [
          {
            commandeId: 'c1',
            clientNom: 'Café du Port',
            adresse: '8 quai Rambaud, Lyon',
            heurePrevue: '07:12:00',
            debutCreneau: null,
            finCreneau: '09:00:00',
            retardMinutes: 0,
          },
        ],
      },
    ],
    nonPlanifiees: [{ commandeId: 'c2', clientNom: 'Bar Nord', adresse: '???', raison: 'Adresse introuvable' }],
    remarques: ["Calculateur d'itinéraires (OSRM) injoignable"],
    trajetsEstimes: true,
    realisable: true,
  };

  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Tournees],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function repondreAuChargement(tournees: unknown[] = []): void {
    http.expectOne('/api/chauffeurs').flush([{ id: 'ch1', nom: 'Karim Démo', telephone: null }]);
    http.expectOne('/api/vehicules').flush([{ id: 'v1', immatriculation: 'AB-123-CD', capaciteKg: 1200 }]);
    http.expectOne((r) => r.url === '/api/commandes').flush([commande]);
    http.expectOne((r) => r.url === '/api/tournees' && r.method === 'GET').flush(tournees);
  }

  it('affiche la proposition puis crée les tournées avec les heures prévues', async () => {
    const fixture = TestBed.createComponent(Tournees);
    const page = fixture.nativeElement as HTMLElement;
    repondreAuChargement();
    await fixture.whenStable();

    bouton(page, 'Optimiser automatiquement').click();
    const optimisation = http.expectOne((r) => r.url === '/api/optimisation');
    expect(optimisation.request.method).toBe('POST');
    optimisation.flush(proposition);
    await fixture.whenStable();

    const texte = page.querySelector('.proposition')?.textContent ?? '';
    expect(texte).toContain('Karim Démo');
    expect(texte).toContain('07:12');
    expect(texte).toContain('1 h 15 de conduite');
    expect(texte).toContain('Bar Nord');
    expect(texte).toContain('OSRM');
    // Le véhicule proposé par l'optimisation est présélectionné
    const vehicule = page.querySelector('.proposition .vehicule-propose select') as HTMLSelectElement;
    expect(vehicule.selectedOptions[0].textContent?.trim()).toBe('AB-123-CD (1200 kg)');

    bouton(page, 'Valider et créer 1 tournée(s)').click();
    const creation = http.expectOne((r) => r.url === '/api/tournees' && r.method === 'POST');
    expect(creation.request.body).toEqual({
      date: '2033-01-10',
      chauffeurId: 'ch1',
      vehiculeId: 'v1',
      commandeIds: ['c1'],
      heuresPrevues: ['07:12'],
    });
    creation.flush({});
    repondreAuChargement([
      {
        id: 't1',
        date: '2033-01-10',
        chauffeurId: 'ch1',
        vehiculeId: null,
        statut: 'PUBLIEE',
        progression: '0/1',
        arrets: [{ ...proposition.tournees[0].arrets[0], id: 'a1', rang: 1, eta: '2033-01-10T06:12:00Z', statut: 'PLANIFIE', livreLe: null }],
      },
    ]);
    await fixture.whenStable();

    expect(page.querySelector('.alerte.succes')?.textContent).toContain('1 tournée(s) créée(s)');
    expect(page.querySelector('.proposition')).toBeNull();
    // 06:12 UTC = 07:12 à Paris en janvier
    expect(page.textContent).toContain('07:12');
  });
});
