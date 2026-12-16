import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { MaLivraison, creneau, detailAttente, jourEnLettres, titre } from './ma-livraison';
import { estPagePublique } from '../../core/auth';
import { SuiviClient } from '../../core/modeles';

const base: SuiviClient = {
  entreprise: 'Primeurs Démo',
  clientNom: 'Café des Terreaux',
  adresse: '5 place des Terreaux, Lyon',
  date: '2026-12-16',
  debutCreneau: '10:00:00',
  finCreneau: '12:00:00',
  etat: 'EN_ROUTE',
  heureEstimee: '2026-12-16T09:30:00Z',
  arretsAvant: 2,
  livreeLe: null,
  nomReceptionnaire: null,
  motifEchec: null,
  misAJourLe: '2026-12-16T09:00:00Z',
};

describe('Ma livraison : textes', () => {
  it('annonce l’avancement de la tournée', () => {
    expect(titre({ ...base, etat: 'PREVUE' })).toBe('Livraison prévue');
    expect(titre(base)).toBe('Votre livreur est en route');
    expect(detailAttente(base)).toBe('Encore 2 livraisons avant la vôtre.');
    expect(detailAttente({ ...base, arretsAvant: 1 })).toBe('Encore 1 livraison avant la vôtre.');
    expect(detailAttente({ ...base, etat: 'PREVUE' })).toBeNull();
  });

  it('prévient quand le livreur est imminent', () => {
    const prochain = { ...base, arretsAvant: 0, heureEstimee: '2026-12-16T09:04:00Z' };
    expect(titre(prochain)).toBe("Votre livreur arrive d'un instant à l'autre");
    expect(detailAttente(prochain)).toBe('Vous êtes sa prochaine livraison.');
  });

  it('donne l’heure de livraison en heure de Paris', () => {
    expect(titre({ ...base, etat: 'LIVREE', livreeLe: '2026-12-16T09:42:00Z' })).toBe('Livrée à 10:42');
  });

  it('formate le jour et le créneau', () => {
    expect(jourEnLettres('2026-12-16')).toBe('mercredi 16 décembre');
    expect(creneau('10:00:00', '12:00:00')).toBe('10:00 – 12:00');
    expect(creneau(null, '12:00:00')).toBe('avant 12:00');
    expect(creneau(null, null)).toBeNull();
  });

  it('ne demande pas de connexion sur les pages des clients', () => {
    expect(estPagePublique('/ma-livraison/abc')).toBe(true);
    expect(estPagePublique('/commandes')).toBe(false);
  });
});

describe('Ma livraison : écran', () => {
  let http: HttpTestingController;

  function afficher(jeton: string) {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(MaLivraison);
    fixture.componentRef.setInput('jeton', jeton);
    fixture.detectChanges();
    return fixture;
  }

  afterEach(() => http.verify());

  it('montre l’heure estimée et le nombre de livraisons avant', async () => {
    const fixture = afficher('jeton-123');
    http.expectOne('/api/public/suivi/jeton-123').flush(base);
    fixture.detectChanges();
    await fixture.whenStable();

    const texte = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texte).toContain('Primeurs Démo');
    expect(texte).toContain('Votre livreur est en route');
    expect(texte).toContain('Arrivée estimée vers 10:30');
    expect(texte).toContain('Encore 2 livraisons avant la vôtre.');
    expect(texte).toContain('10:00 – 12:00');
    fixture.destroy();
  });

  it('explique un échec au client', async () => {
    const fixture = afficher('jeton-123');
    http.expectOne('/api/public/suivi/jeton-123')
      .flush({ ...base, etat: 'NON_LIVREE', motifEchec: 'CLIENT_ABSENT', heureEstimee: null });
    fixture.detectChanges();
    await fixture.whenStable();

    const texte = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texte).toContain('Livraison non effectuée');
    expect(texte).toContain("n'a trouvé personne");
    expect(texte).not.toContain('Arrivée estimée');
    fixture.destroy();
  });

  it('signale un lien inconnu ou expiré', async () => {
    const fixture = afficher('perime');
    http.expectOne('/api/public/suivi/perime').flush('', { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    await fixture.whenStable();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Lien de suivi introuvable');
    fixture.destroy();
  });
});
