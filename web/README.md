# Back-office (Angular 21)

Écrans du gérant : commandes du jour et saisie, import CSV, import IA (relecture avant création),
composition et suivi des tournées.

## Lancer

Prérequis : l'infrastructure (`infra/`, `docker compose up -d`) et le backend (`backend/`,
`mvn spring-boot:run`) tournent.

```bash
npm install
npm start
```

Ouvre http://localhost:4200 et connecte-toi avec `gerant@demo.fr` / `demo`.
Les appels `/api` sont relayés vers http://localhost:8080 par le serveur de développement
(`proxy.conf.json`), donc le backend n'a pas besoin de CORS.

## Connexion

Keycloak, realm `tournees`, client public `back-office` (code + PKCE), avec
[angular-oauth2-oidc](https://github.com/manfredsteyer/angular-oauth2-oidc). Le jeton est ajouté
automatiquement aux appels `/api`. Le back-office est réservé au rôle `GERANT`.
Réglages dans `src/app/core/auth.ts`.

## Organisation

```
src/app/
├── core/          API (api.ts), connexion (auth.ts), types (modeles.ts), libellés
└── pages/
    ├── commandes/   liste par date et saisie manuelle
    ├── import-csv/  envoi du fichier et erreurs ligne par ligne
    ├── import-ia/   analyse d'un e-mail/PDF/photo, relecture, confirmation
    └── tournees/    choix et ordre des arrêts, chauffeur, tournées du jour
```

## Tests et build

```bash
npm test -- --watch=false   # Vitest
npm run build               # sortie dans dist/back-office
```

## Versions

Angular 21, car Angular 22 demande Node 22.22.3+ ou 24.15+ (Node 24.14 installé au départ).
Après une mise à jour de Node : `npx ng update @angular/core@22 @angular/cli@22`, puis
`angular-oauth2-oidc@22`.
