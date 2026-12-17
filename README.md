# SaaS de tournées de livraison

Projet de départ : infrastructure locale, backend Spring Boot (monolithe modulaire) et CI.
Il couvre le « squelette qui marche » : une commande saisie par le gérant devient un arrêt
que le chauffeur voit dans sa tournée du jour, puis valide avec une preuve.

## Contenu

```
.
├── infra/
│   ├── docker-compose.yml          PostgreSQL (pgvector), Kafka (KRaft), Kafka UI, Keycloak, MinIO, Mailpit, Redis
│   └── keycloak/tournees-realm.json  realm, rôles, clients et comptes de démo
├── backend/                        Java 21, Spring Boot 3.5, Spring Modulith
│   └── src/main/java/com/tournees/
│       ├── tenants/                entreprises clientes, utilisateurs, chauffeurs
│       ├── commandes/              clients livrés et commandes
│       ├── tournees/               tournées, arrêts, preuves, incidents
│       ├── optimisation/           répartition et ordre des arrêts (Timefold + OSRM)
│       └── shared/security/        sécurité JWT (Keycloak)
├── web/                            back-office Angular 21 (voir web/README.md)
├── mobile/chauffeur/               app chauffeur Kotlin Multiplatform (Android + iOS)
└── .github/workflows/backend.yml   build + tests à chaque push
```

## Prérequis

- Java 21 et Maven 3.9
- Docker Desktop (ou Docker Engine + Compose)
- `jq` pour les exemples curl (facultatif)

## Démarrer

```bash
# 1. Infrastructure locale
cd infra
docker compose up -d

# 2. Backend (dans un autre terminal)
cd backend
mvn spring-boot:run

# 3. Back-office (dans un troisième terminal) : http://localhost:4200
cd web
npm install
npm start
```

| Service | URL | Identifiants |
| --- | --- | --- |
| Back-office | http://localhost:4200 | gerant@demo.fr / demo |
| API + Swagger UI | http://localhost:8080/swagger-ui.html | jeton JWT |
| Keycloak (admin) | http://localhost:8081 | admin / admin |
| Kafka UI | http://localhost:8090 | — |
| MinIO (console) | http://localhost:9001 | tournees / tournees-secret |
| Mailpit (e-mails envoyés) | http://localhost:8025 | — |
| PostgreSQL | localhost:5432, base `tournees` | tournees / tournees |

Comptes de démo (realm `tournees`) : `gerant@demo.fr` / `demo` et `chauffeur@demo.fr` / `demo`.

## Essayer le parcours complet avec curl

```bash
KC=http://localhost:8081/realms/tournees/protocol/openid-connect/token
API=http://localhost:8080/api

GERANT=$(curl -s $KC -d grant_type=password -d client_id=dev-cli \
  -d username=gerant@demo.fr -d password=demo | jq -r .access_token)
CHAUFFEUR=$(curl -s $KC -d grant_type=password -d client_id=dev-cli \
  -d username=chauffeur@demo.fr -d password=demo | jq -r .access_token)
AUJOURDHUI=$(date +%F)

# Le gérant crée une commande
COMMANDE=$(curl -s -X POST $API/commandes -H "Authorization: Bearer $GERANT" \
  -H "Content-Type: application/json" \
  -d "{\"clientNom\":\"Restaurant Le Midi\",\"adresse\":\"12 rue de la Paix, Paris\",
       \"dateLivraison\":\"$AUJOURDHUI\",\"debutCreneau\":\"08:00\",\"finCreneau\":\"10:00\"}" | jq -r .id)

# Il crée la tournée du chauffeur de démo
curl -s -X POST $API/tournees -H "Authorization: Bearer $GERANT" \
  -H "Content-Type: application/json" \
  -d "{\"date\":\"$AUJOURDHUI\",\"chauffeurId\":\"33333333-3333-3333-3333-333333333333\",
       \"vehiculeId\":\"44444444-4444-4444-4444-444444444444\",\"commandeIds\":[\"$COMMANDE\"]}" | jq

# Le chauffeur voit sa tournée et valide le premier arrêt
ARRET=$(curl -s $API/chauffeurs/moi/tournee-du-jour -H "Authorization: Bearer $CHAUFFEUR" | jq -r '.arrets[0].id')
# La preuve (photo ou signature) est d'abord envoyée dans MinIO ; la clé reçue est citée à la validation
printf '\x89PNG\r\n\x1a\n' > /tmp/preuve.png
CLE=$(curl -s -X POST $API/arrets/$ARRET/photo -H "Authorization: Bearer $CHAUFFEUR" \
  -F "fichier=@/tmp/preuve.png;type=image/png" | jq -r .cle)
curl -s -X POST $API/arrets/$ARRET/livrer -H "Authorization: Bearer $CHAUFFEUR" \
  -H "Content-Type: application/json" \
  -d "{\"photoCle\":\"$CLE\",\"nomReceptionnaire\":\"Paul\"}" | jq
```

Ouvre ensuite Kafka UI : les topics `orders.created`, `routes.planned` et `delivery.events`
contiennent les événements publiés.

## Import IA des commandes

Le gérant colle un e-mail ou envoie un bon de commande (PDF, photo, fichier texte) ; Claude en
extrait les commandes. L'import se fait en deux temps pour que rien ne soit créé sans relecture :

1. `POST /api/commandes/import-ia/analyse` (formulaire : champ `texte` et/ou `fichier`) renvoie
   des propositions avec, pour chacune, `complete` et des `alertes` (date déduite de « demain »,
   adresse manquante, créneau interprété…). Rien n'est enregistré.
2. `POST /api/commandes/import-ia/confirmer` reçoit les commandes relues et corrigées
   (`{"commandes": [...]}`, même format que `POST /api/commandes`) et les crée en « tout ou rien »,
   avec la source `EMAIL_IA`.

Identifiants de l'API Claude, au choix :

```bash
ant auth login                       # connexion par navigateur (compte Claude Console)
export ANTHROPIC_API_KEY=sk-ant-...  # ou une clé d'API
```

Sans identifiants, l'application démarre quand même et l'analyse répond 503. Le modèle
(`claude-opus-5-5`) et l'effort (`medium`) se règlent dans `application.yml`, sous `tournees.ia`.
Si les filtres de sécurité de Claude refusent un document, l'API le rejoue automatiquement sur un
autre modèle (paramètre `fallbacks`, en bêta).

```bash
curl -s -X POST $API/commandes/import-ia/analyse -H "Authorization: Bearer $GERANT" \
  -F texte="Bonjour, merci de livrer demain matin avant 10h 3 caisses au Café du Port, 8 quai Rambaud, Lyon." | jq
```

Chaque analyse est un appel payant à l'API Claude ; les tests utilisent une doublure et n'en font aucun.

## Optimisation des tournées

Sur l'écran Tournées du back-office, **Optimiser automatiquement** (`POST /api/optimisation?date=`)
répartit les commandes à planifier entre les chauffeurs libres ce jour-là et ordonne leurs arrêts.
Le gérant relit la proposition (heure prévue de chaque arrêt, retards éventuels, commandes
écartées), puis la valide : les tournées sont créées avec ces heures prévues.

- **Géocodage** : les adresses sans coordonnées sont localisées par la Géoplateforme de l'IGN
  (gratuit, sans clé, France uniquement) et les coordonnées sont enregistrées sur le client.
  Une adresse introuvable est écartée et signalée.
- **Trajets** : OSRM, en local (voir [infra/osrm/README.md](infra/osrm/README.md)). Sans OSRM,
  les trajets sont estimés à vol d'oiseau et le back-office l'indique.
- **Timefold** (module `optimisation`) : respecter les créneaux et une journée de 10 h au plus
  (contraintes dures), puis rouler le moins possible. Calcul limité à 10 s
  (`tournees.optimisation.duree-max`).
- **Dépôt** : point de départ et de retour des chauffeurs, avec l'heure de départ (7 h par défaut),
  dans la table `tenant` (migration `V2`). Le dépôt de démo est place Bellecour à Lyon.

- **Véhicules** (écran Véhicules du back-office, `/api/vehicules`) : chaque tournée proposée reçoit
  un véhicule libre ce jour-là, les plus grands allant aux tournées les plus longues ; le gérant peut
  le changer avant de valider.

Pas encore pris en compte : la capacité des véhicules dans le calcul (les commandes n'ont pas de
poids) et les horaires propres à chaque chauffeur.

## App chauffeur

L'app mobile (`mobile/chauffeur`, voir son [README](mobile/README.md)) permet au chauffeur de :

- se connecter avec son compte Keycloak ;
- voir sa tournée du jour dans l'ordre, avec l'heure prévue, le créneau et le prochain arrêt ;
- lancer la navigation (Google Maps, Waze, Plans) vers l'adresse ;
- valider une livraison avec une photo (stockée dans MinIO, bucket `preuves-livraison`) ;
- signaler un problème (client absent, refus, adresse introuvable…) ;
- partager sa position GPS pendant la tournée (envoyée toutes les 30 s, conservée hors réseau).

Côté serveur :

- `POST /api/arrets/{id}/photo` (multipart `fichier`) renvoie la clé à citer dans `/livrer` ;
  une clé qui n'appartient pas à l'arrêt est refusée ;
- `POST /api/chauffeurs/moi/positions` reçoit les positions par lots (500 au plus) ;
- `GET /api/chauffeurs/positions` (gérant) donne la dernière position de chaque chauffeur.

## Carte de suivi

La page **Suivi** du back-office montre, pour une date (aujourd'hui par défaut) :

- le dépôt et les arrêts de chaque tournée sur une carte OpenStreetMap (Leaflet), numérotés dans
  l'ordre de passage et colorés selon leur statut (à faire, livré, échec) ;
- la dernière position du chauffeur ce jour-là, estompée si elle date de plus de 10 minutes ;
- l'avancement de chaque tournée, ses échecs et le prochain arrêt.

Elle s'actualise toutes les 30 s (`GET /api/suivi?date=…`). Un clic sur une tournée zoome dessus.

Un clic sur un arrêt (sur la carte ou dans la liste de la tournée choisie) ouvre sa fiche :

- livré : heure, réceptionnaire, commentaire, photo (et signature) de la preuve, et distance
  entre l'adresse du client et l'endroit où le chauffeur a validé (signalée au-delà de 300 m) ;
- échec : motif de l'incident, heure et commentaire du chauffeur.

Routes du gérant : `GET /api/arrets/{id}`, `GET /api/arrets/{id}/photo` et
`GET /api/arrets/{id}/signature` (les fichiers sont lus dans MinIO et passent par le backend,
qui vérifie que l'arrêt appartient à l'entreprise).
Les tuiles viennent des serveurs d'OpenStreetMap, ce qui convient au développement ; en
production, il faudra un fournisseur de tuiles (MapTiler, Stadia…) ou un serveur de tuiles à soi.

## Déploiement

Images Docker (ARM et Intel), charts Helm et pipeline GitHub Actions. Cibles : minikube sur le PC,
serveur gratuit Oracle Cloud avec k3s, ou plus tard AWS EKS. Voir [deploy/README.md](deploy/README.md).

## Tableau de bord

La page **Tableau de bord** du back-office résume une période (aujourd'hui, 7 jours, 30 jours
ou des dates choisies, 92 jours au plus) : `GET /api/tableau-de-bord?du=…&au=…`.

- **Taux de réussite** : livrées / (livrées + non livrées).
- **Dans le créneau** : part des livraisons faites dans le créneau demandé par le client.
- **Écart moyen** : minutes entre l'heure prévue par l'optimisation et l'heure de livraison
  (retard ou avance).
- Livraisons par jour (livrées, non livrées, en attente), motifs des livraisons non faites,
  et les mêmes indicateurs pour chaque chauffeur.

Les arrêts annulés ne comptent pas.

## Notifications des clients

Le client livré reçoit un e-mail si sa commande porte une adresse e-mail (champ du
formulaire, colonne `email` du CSV, ou trouvée par l'import IA) :

| Événement Kafka | E-mail |
| --- | --- |
| `TourneePlanifiee` (`routes.planned`) | « Livraison prévue lundi 14 décembre vers 10:30 » |
| `LivraisonValidee` (`delivery.events`) | « Votre commande a été livrée », avec le réceptionnaire et la photo jointe |
| `IncidentDeclare` (`delivery.events`) | client absent ou adresse introuvable : ce qu'il doit faire (pas pour un refus) |

Le module `notifications` est le premier consommateur Kafka (groupe `notifications`). Il ne
connaît pas d'utilisateur connecté : l'entreprise vient de l'événement. Comme Kafka peut
redélivrer un message, chaque envoi est noté dans la table `notification` sous une clé
unique (type + arrêt) et n'est jamais refait. Si le serveur de mails ne répond pas, le
message est retenté 6 fois toutes les 10 s. Les événements de plus de 24 h ne sont pas
annoncés.

En développement, les e-mails partent vers **Mailpit** (http://localhost:8025), qui les
garde sans rien envoyer sur Internet. Les clients de démo ont l'adresse fictive
`contact@client-demo.test`. Pour couper les envois : `tournees.notifications.actives=false`.
En production, renseigne `MAIL_HOST`, `MAIL_PORT` et les identifiants SMTP d'un fournisseur
(Brevo, Mailjet, Amazon SES…) dans `spring.mail`.

**SMS** : si la commande porte un portable (champ du formulaire, colonne `telephone` du CSV, ou
trouvé par l'import IA), le client reçoit aussi un SMS court pour chaque étape. Le SMS
« Livraison prévue » contient le lien de suivi. Les numéros sont enregistrés au format
international (`06 12 34 56 78` devient `+33612345678`). Chaque canal a sa propre trace dans la
table `notification` : si l'envoi du SMS échoue, seul le SMS est retenté.

| `tournees.sms.fournisseur` | Effet |
| --- | --- |
| `mailpit` (par défaut) | le SMS arrive dans Mailpit comme un e-mail adressé à `33612345678@sms.test` |
| `brevo` | vrais SMS via l'API de Brevo ; clé dans la variable `BREVO_API_KEY` |
| `aucun` | pas de SMS |

Le nom affiché à la place du numéro se règle avec `tournees.sms.expediteur` (11 lettres ou
chiffres au plus). Les clients de démo ont un numéro de la plage réservée à la fiction
(`06 39 98 00 00`).

L'e-mail « Livraison prévue » contient un **lien de suivi** vers une page publique du
back-office, sans compte : `http://localhost:4200/ma-livraison/{jeton}`. Le client y voit
l'avancement (prévue, en route, livrée, non livrée), le nombre de livraisons avant la sienne
et l'heure d'arrivée estimée. Cette heure est celle de l'optimisation, décalée du retard (ou
de l'avance) pris au dernier arrêt terminé ; la page s'actualise chaque minute. Rien n'y
apparaît sur le chauffeur ni sur les autres clients.

- Chaque arrêt a son jeton aléatoire de 256 bits (colonne `stop.jeton_suivi`) : c'est lui
  qui donne accès à la route publique `GET /api/public/suivi/{jeton}`.
- Le lien ne montre plus rien 7 jours après la date de la tournée.
- En production, `SUIVI_CLIENT_URL` donne l'adresse publique de la page.

Les messages Kafka sont du JSON lisible, avec un en-tête `evenement` qui donne leur type
(ex. `LivraisonValidee`) : c'est ce qui permet de décoder un topic qui transporte plusieurs
types d'événements.

## Tests

```bash
cd backend
mvn verify
```

- `ModularityTest` vérifie que les modules respectent leurs frontières et génère leur
  documentation dans `target/spring-modulith-docs` (sans Docker).
- `TourneeFlowTest` joue le parcours complet sur un vrai PostgreSQL et un vrai Kafka
  démarrés par Testcontainers (Docker requis).
- `NotificationsTest` suit un événement jusqu'à l'e-mail (vrai Kafka, messagerie simulée),
  et vérifie qu'un message redélivré n'envoie pas deux fois le même e-mail.

## Choix techniques à connaître

- **Multi-tenant** : le tenant n'est jamais lu dans la requête. `CurrentTenant` le déduit de
  l'identifiant du jeton (`sub`) grâce à la table `app_user`, et chaque requête filtre par
  `tenant_id`. Les identifiants des utilisateurs Keycloak de démo sont fixés dans le realm et
  dans la migration `V1` pour correspondre.
- **Événements** : les services publient des événements Spring ; Spring Modulith les enregistre
  dans sa table `event_publication` (pattern outbox) dans la même transaction, puis les envoie
  dans Kafka grâce à `@Externalized`. Un événement n'est ni perdu ni publié pour une
  transaction annulée.
- **Modules** : une classe à la racine d'un module (`commandes/CommandeService`) est son API ;
  un sous-package (`commandes/web`) est interne. `ModularityTest` échoue si un module accède
  aux classes internes d'un autre.
- **Livraison idempotente** : valider deux fois le même arrêt renvoie le même résultat, sans
  doublon, pour supporter les renvois de l'app hors ligne.
- **Client `dev-cli`** : il autorise la connexion par mot de passe pour curl et Postman.
  À supprimer avant toute mise en production.

## Versions

Le projet utilise Spring Boot 3.5.6, Spring Modulith 1.4.1 et springdoc 2.8.6. Vérifie les
dernières versions compatibles sur https://start.spring.io avant de commencer ; une montée
vers Spring Boot 4 demandera d'adapter quelques dépendances.

## Prochaines étapes (feuille de route)

1. Semaine 1 : faire tourner ce projet, pousser sur GitHub, vérifier que la CI est verte,
   et tester le prototype GPS sur téléphone.
2. Semaines 3–4 : import CSV ✅ et import IA ✅ des commandes, back-office Angular ✅.
3. Semaines 5–6 : optimisation Timefold + OSRM ✅.
4. Semaines 7–8 : app chauffeur (tournée, navigation, photo, incident, GPS) ✅ — reste à
   l'essayer sur un vrai téléphone. Carte de suivi des chauffeurs dans le back-office ✅.
5. Notifications des clients par e-mail et SMS ✅, avec lien de suivi en direct ✅.
   Tableau de bord du gérant ✅.
