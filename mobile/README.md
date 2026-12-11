# App chauffeur (Kotlin Multiplatform)

Dossier réservé à la phase 4 (semaines 7–8). Le prototype GPS de la semaine 1 peut vivre
dans un projet séparé et jetable.

1. Générer le projet sur https://kmp.jetbrains.com : cibles Android et iOS, interface partagée
   (Compose Multiplatform), puis copier le contenu ici.
2. Ouvrir le dossier dans Android Studio (plugin Kotlin Multiplatform installé).
3. Côté iOS, ouvrir `iosApp/iosApp.xcodeproj` dans Xcode sur un Mac.

Connexion Keycloak : realm `tournees`, client `app-chauffeur` (code + PKCE),
redirection `com.tournees.chauffeur:/oauth2redirect`.

Endpoints utilisés par l'app :

- `GET  /api/chauffeurs/moi/tournee-du-jour`
- `POST /api/arrets/{id}/livrer`
- `POST /api/arrets/{id}/incident`
