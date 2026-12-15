import { TestBed } from '@angular/core/testing';
import { computed, signal } from '@angular/core';
import { provideRouter } from '@angular/router';

import { App } from './app';
import { Auth } from './core/auth';

function fausseAuth(roles: string[], nom = 'Gérant Démo') {
  const r = signal(roles);
  return {
    nom: signal(nom),
    erreur: signal<string | null>(null),
    connecte: computed(() => r().length > 0),
    estGerant: computed(() => r().includes('GERANT')),
    deconnecter: () => undefined,
  };
}

async function afficher(auth: ReturnType<typeof fausseAuth>): Promise<HTMLElement> {
  await TestBed.configureTestingModule({
    imports: [App],
    providers: [provideRouter([]), { provide: Auth, useValue: auth }],
  }).compileComponents();
  const fixture = TestBed.createComponent(App);
  await fixture.whenStable();
  return fixture.nativeElement as HTMLElement;
}

describe('App', () => {
  it('affiche le menu et le nom du gérant', async () => {
    const page = await afficher(fausseAuth(['GERANT']));
    const liens = Array.from(page.querySelectorAll('nav a')).map((a) => a.textContent?.trim());
    expect(liens).toEqual(['Commandes', 'Import CSV', 'Import IA', 'Tournées', 'Suivi', 'Véhicules']);
    expect(page.querySelector('.utilisateur')?.textContent).toContain('Gérant Démo');
  });

  it('refuse le back-office à un chauffeur', async () => {
    const page = await afficher(fausseAuth(['CHAUFFEUR'], 'Karim'));
    expect(page.querySelector('nav')).toBeNull();
    expect(page.textContent).toContain('réservé aux gérants');
  });

  it("affiche l'erreur de connexion à Keycloak", async () => {
    const auth = fausseAuth([]);
    auth.erreur.set('Keycloak injoignable');
    const page = await afficher(auth);
    expect(page.querySelector('.alerte.erreur')?.textContent).toContain('Keycloak injoignable');
  });
});
