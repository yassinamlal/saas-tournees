# Serveur gratuit : Oracle Cloud « Always Free » + k3s

Toute la plateforme sur **un seul serveur ARM gratuit** (jusqu'à 4 cœurs et 24 Go de RAM), avec
Kubernetes (k3s), HTTPS Let's Encrypt et déploiement automatique depuis GitHub.

```text
Internet ──► Traefik (k3s, HTTPS Let's Encrypt)
               ├── tournees.mon-domaine.fr       ──► back-office + /api (chart tournees)
               └── auth.tournees.mon-domaine.fr  ──► Keycloak /realms (chart plateforme)
             Postgres, Kafka, MinIO : dans le cluster, sur des volumes persistants
GitHub Actions ──► port 6443 (accès limité au namespace tournees) ──► helm upgrade
```

## 1. Créer le serveur (console Oracle)

1. Compte sur https://www.oracle.com/cloud/free/ (une carte bancaire est demandée pour vérifier
   l'identité ; rien n'est prélevé tant qu'on reste dans l'offre gratuite).
2. **Compute > Instances > Create instance** :
   - Image : **Ubuntu 24.04** ; forme : **VM.Standard.A1.Flex** (Ampere, ARM), par exemple
     **4 OCPU et 24 Go** (le maximum gratuit) ;
   - ajouter ta clé SSH publique ;
   - si « Out of capacity » s'affiche, réessayer plus tard ou dans un autre domaine de disponibilité.
3. **Réseau** : dans la *Security List* du sous-réseau (Networking > Virtual Cloud Networks),
   ajouter des règles entrantes TCP depuis `0.0.0.0/0` pour les ports **80**, **443** et **6443**.
4. Noter l'**adresse IP publique** de l'instance.

> Une instance gratuite laissée quasi inactive pendant longtemps peut être récupérée par Oracle :
> voir leurs conditions. Une application utilisée n'est pas concernée.

## 2. Nom de domaine

Créer deux enregistrements DNS **A** vers l'adresse IP publique :
`tournees.mon-domaine.fr` et `auth.tournees.mon-domaine.fr`.
Un domaine coûte environ 10 €/an ; un sous-domaine gratuit (DuckDNS…) convient pour essayer.

## 3. Installer (sur le serveur, une seule fois)

```bash
ssh ubuntu@ADRESSE-IP
git clone https://github.com/yassinamlal/saas-tournees.git && cd saas-tournees
DOMAINE=tournees.mon-domaine.fr EMAIL=moi@exemple.fr ./deploy/oracle/installer-serveur.sh
```

Le script (relançable sans risque) :
- ouvre les ports 80, 443 et 6443 dans le pare-feu d'Ubuntu ;
- installe **k3s**, **Helm** et **cert-manager** avec un émetteur **Let's Encrypt** ;
- génère les mots de passe (Postgres, MinIO, Keycloak) dans des Secrets Kubernetes ;
- installe la **plateforme** : Postgres, Kafka, MinIO, Keycloak (realm de production, sans
  client `dev-cli`, console d'administration non publiée) ;
- donne aux comptes de démonstration un **mot de passe aléatoire** (dans `~/tournees-comptes-demo.txt`) ;
- crée l'accès de déploiement de GitHub : il peut mettre à jour l'application, mais ni lire
  les autres namespaces, ni supprimer les bases (`~/kubeconfig-github.yaml`).

## 4. Brancher GitHub

Dans **Settings > Secrets and variables > Actions** du dépôt :

| Type | Nom | Valeur |
|---|---|---|
| Secret | `KUBECONFIG_ORACLE` | contenu de `~/kubeconfig-github.yaml` (puis supprimer le fichier) |
| Variable | `DOMAINE` | `tournees.mon-domaine.fr` |
| Variable | `DOMAINE_AUTH` | facultatif, `auth.tournees.mon-domaine.fr` par défaut |

Puis **Actions > Déploiement > Run workflow** sur `main` (ou la prochaine fusion) : images
construites pour ARM, déploiement, certificat HTTPS obtenu en une minute environ.

**Images privées ?** Si le déploiement échoue avec `ImagePullBackOff`, rendre les paquets
`tournees-backend` et `tournees-web` publics (GitHub > Packages > Package settings), ou relancer
le script avec `GHCR_UTILISATEUR=… GHCR_TOKEN=…` (jeton avec le droit `read:packages`) et
régler la variable `GHCR_PRIVE` à `true`.

## Au quotidien

```bash
kubectl -n tournees get pods                         # sur le serveur
kubectl -n tournees logs -f deploy/tournees-backend
helm -n tournees history tournees                    # versions déployées
helm -n tournees rollback tournees <révision>        # revenir en arrière
kubectl -n tournees port-forward svc/keycloak 8180:8080   # console Keycloak : http://localhost:8180/admin
```

Pour la console Keycloak depuis ton PC : `ssh -L 8180:localhost:8180 ubuntu@ADRESSE-IP`, puis la
commande `port-forward` ci-dessus sur le serveur. Mot de passe `admin` :
`kubectl -n tournees get secret plateforme -o jsonpath='{.data.KEYCLOAK_ADMIN_PASSWORD}' | base64 -d`

## E-mails et app mobile

- **E-mails aux clients** : SMTP gratuit de Brevo (300 par jour). Ajouter `MAIL_USERNAME` et
  `MAIL_PASSWORD` au Secret `tournees-backend`, puis `TOURNEES_NOTIFICATIONS_ACTIVES: "true"`
  dans `values-oracle.yaml`. Les SMS sont payants partout : désactivés.
- **App chauffeur** : mettre le domaine dans `mobile/chauffeur/environnements/production.properties`,
  puis `./gradlew :composeApp:assembleRelease -Penvironnement=production`.

## Sauvegardes

Les données sont sur le disque du serveur (volumes `local-path` de k3s). À mettre en place :
une sauvegarde régulière de Postgres (`pg_dump`) vers un stockage externe, par exemple
l'Object Storage gratuit d'Oracle (20 Go).
