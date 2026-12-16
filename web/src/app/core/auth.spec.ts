import { CONFIGURATION_LOCALE, lireConfiguration } from './auth';

function reponse(corps: unknown, ok = true): typeof fetch {
  return (async () => ({ ok, json: async () => corps }) as Response) as typeof fetch;
}

describe('Configuration du back-office', () => {
  it('lit l’URL Keycloak de /config.json', async () => {
    const config = await lireConfiguration(reponse({ keycloak: 'https://auth.exemple.fr/realms/tournees' }));
    expect(config.keycloak).toBe('https://auth.exemple.fr/realms/tournees');
  });

  it('garde la configuration locale si le fichier manque ou est illisible', async () => {
    expect(await lireConfiguration(reponse({}, false))).toEqual(CONFIGURATION_LOCALE);
    expect(await lireConfiguration((async () => { throw new Error('réseau'); }) as typeof fetch)).toEqual(CONFIGURATION_LOCALE);
  });
});
