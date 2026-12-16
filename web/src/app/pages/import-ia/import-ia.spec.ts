import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';

import { ImportIa, LigneProposee, problemeLigne, versCommande, versLignes } from './import-ia';
import { PropositionImportIa } from '../../core/modeles';

const proposition: PropositionImportIa = {
  commandes: [
    {
      clientNom: 'Épicerie Sud',
      adresse: '4 place Bellecour, Lyon',
      dateLivraison: '2032-05-10',
      debutCreneau: '08:00:00',
      finCreneau: '10:00:00',
      notes: '6 cagettes',
      clientEmail: 'achats@epicerie-sud.fr',
      clientTelephone: '+33612345678',
      complete: true,
      alertes: ['Date déduite de « lundi prochain »'],
    },
    {
      clientNom: 'Bar Nord',
      adresse: null,
      dateLivraison: '2032-05-10',
      debutCreneau: null,
      finCreneau: null,
      notes: null,
      clientEmail: null,
      clientTelephone: null,
      complete: false,
      alertes: ['Adresse de livraison manquante'],
    },
  ],
  remarques: [],
};

describe('Import IA : conversions', () => {
  it('transforme les propositions en lignes modifiables', () => {
    const [a, b] = versLignes(proposition);
    expect(a).toMatchObject({ garder: true, debutCreneau: '08:00', finCreneau: '10:00', notes: '6 cagettes' });
    expect(b.adresse).toBe('');
  });

  it('signale les lignes incomplètes ou incohérentes', () => {
    const [a, b] = versLignes(proposition);
    expect(problemeLigne(a)).toBeNull();
    expect(problemeLigne(b)).toBe('Adresse manquante');
    expect(problemeLigne({ ...a, debutCreneau: '12:00', finCreneau: '09:00' })).toBe('Créneau incohérent');
    expect(problemeLigne({ ...a, clientEmail: 'achats chez epicerie' })).toBe('E-mail invalide');
    expect(problemeLigne({ ...a, clientEmail: '' })).toBeNull();
    expect(problemeLigne({ ...a, clientTelephone: '06 12' })).toBe('Portable invalide');
    expect(problemeLigne({ ...a, clientTelephone: '06 12 34 56 78' })).toBeNull();
  });

  it('envoie des valeurs nettoyées au backend', () => {
    const ligne: LigneProposee = { ...versLignes(proposition)[0], clientNom: '  Épicerie Sud ', notes: ' ', finCreneau: '',
      clientEmail: ' achats@epicerie-sud.fr ' };
    expect(versCommande(ligne)).toEqual({
      clientNom: 'Épicerie Sud',
      adresse: '4 place Bellecour, Lyon',
      dateLivraison: '2032-05-10',
      debutCreneau: '08:00',
      finCreneau: null,
      notes: null,
      clientEmail: 'achats@epicerie-sud.fr',
      clientTelephone: '+33612345678',
    });
    expect(versCommande({ ...ligne, clientEmail: '  ' }).clientEmail).toBeNull();
  });
});

describe('Import IA : écran', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ImportIa],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('analyse, bloque la confirmation tant qu\'une ligne est incomplète, puis crée les commandes gardées', async () => {
    const fixture = TestBed.createComponent(ImportIa);
    const page = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();

    const zone = page.querySelector('textarea') as HTMLTextAreaElement;
    zone.value = 'Bonjour, livrez lundi prochain…';
    zone.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    (Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.includes('Analyser')) as HTMLButtonElement).click();

    const analyse = http.expectOne('/api/commandes/import-ia/analyse');
    expect(analyse.request.body).toBeInstanceOf(FormData);
    expect((analyse.request.body as FormData).has('texte')).toBe(true);
    analyse.flush(proposition);
    await fixture.whenStable();

    expect(page.querySelectorAll('.proposition').length).toBe(2);
    expect(page.textContent).toContain('Date déduite de « lundi prochain »');
    const confirmer = () =>
      Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.includes('Créer')) as HTMLButtonElement;
    expect(confirmer().disabled).toBe(true);

    // On écarte la ligne sans adresse
    const cases = page.querySelectorAll<HTMLInputElement>('.proposition input[type=checkbox]');
    cases[1].click();
    await fixture.whenStable();
    expect(confirmer().disabled).toBe(false);
    expect(confirmer().textContent).toContain('Créer 1 commande(s)');

    confirmer().click();
    const confirmation = http.expectOne('/api/commandes/import-ia/confirmer');
    expect(confirmation.request.body.commandes).toEqual([
      {
        clientNom: 'Épicerie Sud',
        adresse: '4 place Bellecour, Lyon',
        dateLivraison: '2032-05-10',
        debutCreneau: '08:00',
        finCreneau: '10:00',
        notes: '6 cagettes',
        clientEmail: 'achats@epicerie-sud.fr',
        clientTelephone: '+33612345678',
      },
    ]);
    confirmation.flush({ lignesLues: 1, importees: 1, erreurs: [] });
    await fixture.whenStable();

    expect(page.querySelector('.alerte.succes')?.textContent).toContain('1 commande(s) créée(s)');
  });

  it("affiche le message du backend si l'IA est indisponible", async () => {
    const fixture = TestBed.createComponent(ImportIa);
    const composant = fixture.componentInstance as unknown as { texte: string; analyser: () => void };
    composant.texte = 'commande';
    composant.analyser();
    http
      .expectOne('/api/commandes/import-ia/analyse')
      .flush({ detail: 'Import IA non configuré' }, { status: 503, statusText: 'Service Unavailable' });
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).querySelector('.alerte.erreur')?.textContent).toContain(
      'Import IA non configuré',
    );
  });
});
