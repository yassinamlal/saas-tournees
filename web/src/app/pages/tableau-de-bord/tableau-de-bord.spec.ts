import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { TableauDeBordPage, accord, bornes, ecart, graduations, pourcent } from './tableau-de-bord';
import { TableauDeBord } from '../../core/modeles';

describe('Tableau de bord : calculs d’affichage', () => {
  it('calcule les bornes des périodes', () => {
    expect(bornes('jour', '2026-12-16')).toEqual({ du: '2026-12-16', au: '2026-12-16' });
    expect(bornes('semaine', '2026-12-16')).toEqual({ du: '2026-12-10', au: '2026-12-16' });
    expect(bornes('mois', '2026-03-01')).toEqual({ du: '2026-01-31', au: '2026-03-01' });
  });

  it('gradue l’axe avec des valeurs rondes', () => {
    expect(graduations(0)).toEqual([0]);
    expect(graduations(3)).toEqual([0, 1, 2, 3]);
    expect(graduations(7)).toEqual([0, 2, 4, 6, 8]);
    expect(graduations(37)).toEqual([0, 10, 20, 30, 40]);
  });

  it('formate écarts et pourcentages', () => {
    expect(ecart(13)).toBe('13 min de retard');
    expect(ecart(-5)).toBe("5 min d'avance");
    expect(ecart(0)).toBe("à l'heure");
    expect(ecart(null)).toBe('—');
    expect(pourcent(66.7)).toBe('66,7 %');
    expect(pourcent(null)).toBe('—');
    expect(accord(1, 'livrée', 'livrées')).toBe('1 livrée');
    expect(accord(0, 'livrée', 'livrées')).toBe('0 livrée');
    expect(accord(3, 'livrée', 'livrées')).toBe('3 livrées');
  });
});

describe('Tableau de bord : écran', () => {
  const donnees: TableauDeBord = {
    du: '2026-12-15',
    au: '2026-12-16',
    totaux: {
      tournees: 2, arrets: 7, livrees: 3, nonLivrees: 3, enAttente: 1,
      tauxReussite: 50, ponctualite: 66.7, ecartMoyenMinutes: 13,
    },
    parJour: [
      { date: '2026-12-15', livrees: 2, nonLivrees: 2, enAttente: 0 },
      { date: '2026-12-16', livrees: 1, nonLivrees: 1, enAttente: 1 },
    ],
    echecsParMotif: [{ motif: 'CLIENT_ABSENT', nombre: 2 }, { motif: 'ADRESSE_INTROUVABLE', nombre: 1 }],
    parChauffeur: [{
      chauffeurId: 'k', nom: 'Karim Benali',
      indicateurs: {
        tournees: 1, arrets: 4, livrees: 2, nonLivrees: 2, enAttente: 0,
        tauxReussite: 50, ponctualite: 50, ecartMoyenMinutes: 25,
      },
    }],
  };

  it('charge les 7 derniers jours et affiche indicateurs, graphique, motifs et chauffeurs', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(TableauDeBordPage);
    fixture.detectChanges();

    const requete = http.expectOne((r) => r.url === '/api/tableau-de-bord');
    expect(requete.request.params.has('du')).toBe(true);
    requete.flush(donnees);
    fixture.detectChanges();
    await fixture.whenStable();

    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('.hero')?.textContent).toContain('50 %');
    expect(page.textContent).toContain('13 min de retard');
    expect(page.querySelectorAll('.colonnes .jour')).toHaveLength(2);
    expect(page.querySelectorAll('.segment.livrees')).toHaveLength(2);
    expect(page.querySelector('.motifs')?.textContent).toContain('Client absent');
    expect(page.querySelector('.chauffeurs')?.textContent).toContain('Karim Benali');

    // Le bouton « 30 jours » recharge la période
    (Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.includes('30 jours')) as HTMLButtonElement).click();
    http.expectOne((r) => r.url === '/api/tableau-de-bord').flush(donnees);
    http.verify();
  });
});
