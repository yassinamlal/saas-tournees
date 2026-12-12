import { HttpErrorResponse } from '@angular/common/http';

import { heure, messageErreur } from './api';
import { decoderJwt } from './auth';

describe('messageErreur', () => {
  it('reprend le détail renvoyé par le backend', () => {
    const e = new HttpErrorResponse({ status: 503, error: { detail: "L'IA est indisponible" } });
    expect(messageErreur(e)).toBe("L'IA est indisponible");
  });

  it('explique un serveur injoignable', () => {
    expect(messageErreur(new HttpErrorResponse({ status: 0 }))).toContain('port 8080');
  });

  it('donne un message selon le code sinon', () => {
    expect(messageErreur(new HttpErrorResponse({ status: 403 }))).toContain('droits');
    expect(messageErreur(new HttpErrorResponse({ status: 500 }))).toBe('Erreur 500');
  });
});

describe('heure', () => {
  it('raccourcit les heures du backend', () => {
    expect(heure('08:30:00')).toBe('08:30');
    expect(heure(null)).toBe('');
  });
});

describe('decoderJwt', () => {
  it('lit les rôles Keycloak, y compris avec des accents', () => {
    const contenu = { name: 'Gérant Démo', realm_access: { roles: ['GERANT'] } };
    const octets = new TextEncoder().encode(JSON.stringify(contenu));
    const base64url = btoa(String.fromCharCode(...octets)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
    expect(decoderJwt(`entete.${base64url}.signature`)).toEqual(contenu);
  });
});
