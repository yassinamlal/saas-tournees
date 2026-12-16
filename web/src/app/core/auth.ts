import { Injectable, computed, inject, signal } from '@angular/core';
import { AuthConfig, OAuthService } from 'angular-oauth2-oidc';

/** Connexion Keycloak : realm « tournees », client public « back-office » (code + PKCE). */
export const authConfig: AuthConfig = {
  issuer: 'http://localhost:8081/realms/tournees',
  clientId: 'back-office',
  responseType: 'code',
  scope: 'openid profile email',
  redirectUri: window.location.origin + '/',
  postLogoutRedirectUri: window.location.origin + '/',
  // Keycloak en local répond en http
  requireHttps: false,
};

@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly oauth = inject(OAuthService);
  private readonly roles = signal<string[]>([]);

  readonly nom = signal('');
  /** Page publique (lien de suivi du client) : pas de connexion Keycloak. */
  readonly publique = signal(estPagePublique(window.location.pathname));
  readonly erreur = signal<string | null>(null);
  readonly connecte = computed(() => this.roles().length > 0 || this.nom() !== '');
  readonly estGerant = computed(() => this.roles().includes('GERANT'));

  /** Appelé au démarrage : termine la connexion au retour de Keycloak, ou y envoie l'utilisateur. */
  async demarrer(): Promise<void> {
    if (this.publique()) {
      return;
    }
    this.oauth.configure(authConfig);
    this.oauth.setupAutomaticSilentRefresh();
    this.oauth.events.subscribe(() => this.lireJeton());
    try {
      await this.oauth.loadDiscoveryDocumentAndLogin();
      this.lireJeton();
      // Keycloak ajoute ?iss=… au retour de connexion : on le retire de la barre d'adresse
      const url = new URL(window.location.href);
      if (url.searchParams.has('iss')) {
        url.searchParams.delete('iss');
        window.history.replaceState(window.history.state, '', url.pathname + url.search + url.hash);
      }
    } catch {
      this.erreur.set('Keycloak injoignable : lance « docker compose up -d » dans infra/');
    }
  }

  deconnecter(): void {
    this.oauth.logOut();
  }

  private lireJeton(): void {
    const jeton = this.oauth.getAccessToken();
    if (!jeton || !this.oauth.hasValidAccessToken()) {
      return;
    }
    const contenu = decoderJwt(jeton);
    const realmAccess = contenu['realm_access'] as { roles?: string[] } | undefined;
    this.roles.set(realmAccess?.roles ?? []);
    this.nom.set(
      (contenu['name'] as string) || (contenu['preferred_username'] as string) || (contenu['email'] as string) || '',
    );
  }
}

/** Les pages ouvertes par les clients livrés, sans compte. */
export function estPagePublique(chemin: string): boolean {
  return chemin.startsWith('/ma-livraison/');
}

export function decoderJwt(jeton: string): Record<string, unknown> {
  const partie = jeton.split('.')[1] ?? '';
  const base64 = partie.replace(/-/g, '+').replace(/_/g, '/');
  const octets = Uint8Array.from(atob(base64), (c) => c.charCodeAt(0));
  return JSON.parse(new TextDecoder().decode(octets)) as Record<string, unknown>;
}
