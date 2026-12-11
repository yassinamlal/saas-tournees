# Back-office et page de suivi (Angular)

Dossier réservé à la phase 2 (semaines 3–4).

```bash
npm install -g @angular/cli
ng new web --directory . --routing --style=scss --ssr=false
npm install angular-oauth2-oidc
```

Connexion Keycloak : realm `tournees`, client `back-office` (code + PKCE),
URL `http://localhost:8081/realms/tournees`, redirection `http://localhost:4200/*`.

Le client TypeScript de l'API peut être généré depuis `http://localhost:8080/v3/api-docs`
avec `openapi-generator-cli` (générateur `typescript-angular`).
