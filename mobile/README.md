# App chauffeur (Kotlin Multiplatform)

Projet : `mobile/chauffeur` (Android + iOS, interface partagée en Compose Multiplatform).

| Dossier | Contenu |
|---|---|
| `shared/src/commonMain` | écrans, logique (`ModeleTournee`), appels API (`ApiChauffeur`, Ktor), connexion Keycloak (`Session`) |
| `shared/src/androidMain` | GPS (service au premier plan), appareil photo, navigation |
| `shared/src/iosMain` | GPS (CLLocationManager), appareil photo, Plans |
| `shared/src/commonTest` | tests de la logique, sans téléphone (serveur simulé) |
| `composeApp` | application Android (`MainActivity`) |
| `iosApp` | application iOS (Xcode, sur Mac) |

## Parcours du chauffeur

1. **Se connecter** : la page Keycloak s'ouvre dans le navigateur (realm `tournees`, client
   `app-chauffeur`, code + PKCE, retour sur `com.tournees.chauffeur:/oauth2redirect`).
   La session du navigateur est éphémère : après « Se déconnecter », le compte suivant
   retape son identifiant (téléphone partagé).
2. **Ma tournée** : arrêts dans l'ordre, heure prévue, créneau du client, prochain arrêt mis
   en avant, progression. Le partage de position démarre tant qu'il reste des arrêts.
3. **Un arrêt** : « Y aller » ouvre Google Maps / Waze / Plans ; « Livré : prendre la photo »
   puis « Valider la livraison » (nom du réceptionnaire et commentaire facultatifs) ;
   « Signaler un problème » (client absent, refus, adresse introuvable, autre).

La photo est réduite (1600 px, JPEG) avant l'envoi, puis la livraison est validée avec la clé
reçue et la dernière position GPS. Les positions sont envoyées toutes les 30 s par lots ;
sans réseau, elles attendent (3 000 au plus) et partent au retour de la connexion.

Endpoints utilisés :

- `GET  /api/chauffeurs/moi/tournee-du-jour`
- `POST /api/arrets/{id}/photo` (multipart `fichier`) → `{"cle": …}`
- `POST /api/arrets/{id}/livrer` (`photoCle` = la clé reçue)
- `POST /api/arrets/{id}/incident`
- `POST /api/chauffeurs/moi/positions`

## Compiler et tester (Linux, Mac ou Windows)

```bash
cd mobile/chauffeur
./gradlew :shared:testAndroidHostTest      # tests de la logique
./gradlew :composeApp:assembleDebug        # APK : composeApp/build/outputs/apk/debug/
```

`local.properties` doit indiquer le SDK Android (`sdk.dir=…`), Android Studio le crée tout seul.

## Essayer sur un téléphone Android ou l'émulateur

Le backend (`8080`), Keycloak (`8081`) et MinIO doivent tourner sur le PC (voir le README
principal). L'app appelle `localhost` : on redirige les ports du téléphone vers le PC, ce qui
garde le même émetteur de jeton (`http://localhost:8081/realms/tournees`) que celui attendu
par le backend.

```bash
adb reverse tcp:8080 tcp:8080
adb reverse tcp:8081 tcp:8081
./gradlew :composeApp:installDebug
```

Connexion avec `chauffeur@demo.fr` / `demo`. Il faut une tournée **publiée pour aujourd'hui**
pour ce chauffeur (back-office : Tournées → Optimiser → Valider, à la date du jour).

Le http en clair n'est autorisé que dans la version de développement
(`composeApp/src/debug/AndroidManifest.xml`).

### Avec le backend déployé sur minikube

Arrêter le backend de développement (il occupe le port 8080), puis faire pointer le port 8080
du PC vers le cluster (voir `deploy/minikube/README.md`) :

```bash
kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 8080:80
```

Les commandes `adb reverse` ci-dessus restent les mêmes.

## Environnements : local, staging, production

Les adresses du serveur sont choisies **à la compilation**, dans
`chauffeur/environnements/<environnement>.properties` :

| Environnement | API et Keycloak | Nom de l'app |
|---|---|---|
| `local` (par défaut) | `http://localhost:8080`, `:8081` (adb reverse) | Tournées Chauffeur (local) |
| `staging` | `https://staging.tournees.exemple.fr`, `https://auth.staging…` | Tournées Chauffeur (staging) |
| `production` | `https://tournees.exemple.fr`, `https://auth.tournees…` | Tournées Chauffeur |

```bash
./gradlew :composeApp:assembleDebug                              # local
./gradlew :composeApp:assembleDebug -Penvironnement=staging
./gradlew :composeApp:assembleRelease -Penvironnement=production
```

- La tâche `:shared:genererEnvironnement` écrit `Environnement.kt` (dans `shared/build/`),
  lu par `Config.kt` : le même code sert Android et iOS.
- Hors `local`, la compilation **refuse une adresse en http** : jamais de jeton ni de photo
  en clair sur le réseau.
- Sous Xcode, choisir l'environnement par la variable `ORG_GRADLE_PROJECT_environnement`
  (réglages du schéma > Run > Arguments > Environment Variables).
- Les adresses de staging et de production doivent suivre celles de
  `deploy/helm/tournees/values-*.yaml` ; elles seront à mettre à jour avec le vrai domaine.

## iOS (sur Mac)

Ouvrir `iosApp/iosApp.xcodeproj` dans Xcode, choisir son équipe de signature et lancer.
`Info.plist` contient déjà les textes des permissions (position, appareil photo), le mode
d'arrière-plan « location » et l'accès http au réseau local. Sur le simulateur, la photo est
choisie dans la photothèque. Le code iOS n'a pas pu être compilé sous Linux : la première
compilation sur Mac peut demander de petites corrections.
