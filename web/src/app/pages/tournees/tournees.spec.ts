import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { Tournees } from './tournees';
import { Commande, Tournee } from '../../core/modeles';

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

describe('Tournées : choix du véhicule', () => {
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

  function bouton(page: HTMLElement, texte: string): HTMLButtonElement {
    return [...page.querySelectorAll('button')].find((b) =>
      b.textContent?.includes(texte),
    ) as HTMLButtonElement;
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
