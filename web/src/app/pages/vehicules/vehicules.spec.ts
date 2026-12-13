import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { Vehicules } from './vehicules';
import { Vehicule } from '../../core/modeles';

const camion: Vehicule = { id: 'v1', immatriculation: 'AB-123-CD', capaciteKg: 1200 };

const bouton = (page: HTMLElement, texte: string) =>
  Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === texte) as HTMLButtonElement;

async function saisir(fixture: { whenStable(): Promise<unknown> }, champ: HTMLInputElement, valeur: string) {
  champ.value = valeur;
  champ.dispatchEvent(new Event('input'));
  await fixture.whenStable();
}

describe('Véhicules', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Vehicules],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function ouvrir(vehicules: Vehicule[] = [camion]) {
    const fixture = TestBed.createComponent(Vehicules);
    http.expectOne('/api/vehicules').flush(vehicules);
    await fixture.whenStable();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  it('liste les véhicules avec leur capacité', async () => {
    const { page } = await ouvrir();
    expect(page.querySelector('tbody')?.textContent).toContain('AB-123-CD');
    expect(page.querySelector('tbody')?.textContent).toContain('1200 kg');
  });

  it('ajoute un véhicule, capacité vide envoyée à null', async () => {
    const { fixture, page } = await ouvrir([]);
    expect(page.textContent).toContain('Aucun véhicule');
    await saisir(fixture, page.querySelector('input[name=immatriculation]') as HTMLInputElement, ' ef-456-gh ');

    bouton(page, 'Ajouter').click();
    const creation = http.expectOne((r) => r.method === 'POST' && r.url === '/api/vehicules');
    expect(creation.request.body).toEqual({ immatriculation: 'ef-456-gh', capaciteKg: null });
    creation.flush({ id: 'v2', immatriculation: 'EF-456-GH', capaciteKg: 1000 });
    http.expectOne('/api/vehicules').flush([{ id: 'v2', immatriculation: 'EF-456-GH', capaciteKg: 1000 }]);
    await fixture.whenStable();

    expect(page.querySelector('.alerte.succes')?.textContent).toContain('EF-456-GH ajouté');
    expect(page.querySelector('tbody')?.textContent).toContain('1000 kg');
  });

  it('modifie la capacité dans le tableau', async () => {
    const { fixture, page } = await ouvrir();
    bouton(page, 'Modifier').click();
    await fixture.whenStable();
    await saisir(fixture, page.querySelector('tbody input[type=number]') as HTMLInputElement, '3500');

    bouton(page, 'Enregistrer').click();
    const requete = http.expectOne((r) => r.method === 'PUT' && r.url === '/api/vehicules/v1');
    expect(requete.request.body).toEqual({ immatriculation: 'AB-123-CD', capaciteKg: 3500 });
    requete.flush({ ...camion, capaciteKg: 3500 });
    http.expectOne('/api/vehicules').flush([{ ...camion, capaciteKg: 3500 }]);
    await fixture.whenStable();

    expect(page.querySelector('tbody')?.textContent).toContain('3500 kg');
    expect(page.querySelector('tbody input')).toBeNull();
  });

  it("explique pourquoi un véhicule affecté à une tournée ne peut pas être supprimé", async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const { fixture, page } = await ouvrir();

    bouton(page, 'Supprimer').click();
    http
      .expectOne((r) => r.method === 'DELETE' && r.url === '/api/vehicules/v1')
      .flush({ detail: 'Ce véhicule est affecté à une tournée' }, { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();

    expect(page.querySelector('.alerte.erreur')?.textContent).toContain('affecté à une tournée');
    expect(page.querySelector('tbody')?.textContent).toContain('AB-123-CD');
  });
});
