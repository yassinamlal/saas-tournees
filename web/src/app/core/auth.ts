import { Injectable, computed, inject, signal } from '@angular/core';
import { AuthConfig, OAuthService } from 'angular-oauth2-oidc';

/**
 * Réglages lus au démarrage dans /config.json : le même build sert en local, en staging et en
 * production. En conteneur, ce fichier est écrit au lancement à partir des variables d'environnement
 * (web/docker/config.sh).
 */
export interface ConfigurationWeb {
  /** URL du realm Keycloak, par exemple https://auth.exemple.fr/realms/tournees */
  keycloak: string;
}

export const CONFIGURATION_LOCALE: ConfigurationWeb = { keycloak: 'http://localhost:8081/realms/tournees' };

export async function lireConfiguration(chargeur: typeof fetch = fetch): Promise<ConfigurationWeb> {
  try {
    const reponse = await chargeur('/config.json', { cache: 'no-store' });
    if (!reponse.ok) return CONFIGURATION_LOCALE;
    const config = (await reponse.json()) as Partial<ConfigurationWeb>;
    return { ...CONFIGURATION_LOCALE, ...config };
  } catch {
    return CONFIGURATION_LOCALE;
  }
}

/** Connexion Keycloak : realm « tournees », client public « back-office » (code + PKCE). */
export const authConfig: AuthConfig = {
  issuer: CONFIGURATION_LOCALE.keycloak,
  clientId: 'back-office',
  responseType: 'code',
  scope: 'openid profile email',
  redirectUri: window.location.origin + '/',
  postLogoutRedirectUri: window.location.origin + '/',
  // http accepté seulement pour localhost (Keycloak de développement) ; HTTPS exigé ailleurs
  requireHttps: 'remoteOnly',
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
    const config = await lireConfiguration();
    this.oauth.configure({ ...authConfig, issuer: config.keycloak });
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
      this.erreur.set(
        location.hostname === 'localhost'
          ? 'Keycloak injoignable : lance « docker compose up -d » dans infra/'
          : 'Service de connexion injoignable, réessaie dans un instant',
      );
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
