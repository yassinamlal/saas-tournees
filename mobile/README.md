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

Les adresses sont dans `shared/src/commonMain/.../Config.kt`. Le http en clair n'est autorisé
que dans la version de développement (`composeApp/src/debug/AndroidManifest.xml`) ; en
production, le backend et Keycloak devront être en https.

## iOS (sur Mac)

Ouvrir `iosApp/iosApp.xcodeproj` dans Xcode, choisir son équipe de signature et lancer.
`Info.plist` contient déjà les textes des permissions (position, appareil photo), le mode
d'arrière-plan « location » et l'accès http au réseau local. Sur le simulateur, la photo est
choisie dans la photothèque. Le code iOS n'a pas pu être compilé sous Linux : la première
compilation sur Mac peut demander de petites corrections.
