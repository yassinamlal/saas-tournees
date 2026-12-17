# Déploiement

| Élément | Fichier |
|---|---|
| Image du backend (Spring Boot, sans root) | `backend/Dockerfile` |
| Image du back-office (nginx, sans root) | `web/Dockerfile`, `web/docker/` |
| Chart Helm (backend, back-office, ingress, autoscaling) | `deploy/helm/tournees/` |
| Pipeline CI/CD | `.github/workflows/deploiement.yml`, `.github/actions/deployer/` |

## Le pipeline

| Événement | Ce qui se passe |
|---|---|
| Pull request | Tests ; lint du chart et construction des images si le déploiement change |
| Fusion dans `main` | Tests, images poussées dans ECR (tag = SHA du commit), déploiement en **staging** |
| Tag `v1.2.0` | Déploiement en **production** des images de ce commit, après validation manuelle |

La production ne reconstruit jamais d'image : elle déploie celle qui est passée par staging.
`helm upgrade --atomic` revient tout seul à la version précédente si les nouveaux pods ne démarrent pas.

## Essayer les images en local

```bash
docker build -t tournees-backend:local backend
docker build -t tournees-web:local web
docker run --rm -p 8096:8080 -e KEYCLOAK_URL=http://localhost:8081/realms/tournees tournees-web:local
```

Le back-office lit l'URL de Keycloak dans `/config.json`, écrit au démarrage du conteneur à partir
de `KEYCLOAK_URL` : la même image sert en staging et en production.

## Essayer le chart sur minikube

Déploiement complet sur un cluster local, avec le même chart : voir
[minikube/README.md](minikube/README.md).

## Brancher AWS (une seule fois)

1. **Dépôts ECR** `tournees-backend` et `tournees-web` (région `eu-west-3`, Paris).
2. **Fournisseur OIDC GitHub** dans IAM (`token.actions.githubusercontent.com`), puis un rôle
   que seul ce dépôt peut prendre (condition `repo:yassinamlal/saas-tournees:*`), avec le droit
   de pousser dans ECR et de lire le cluster EKS. Aucune clé AWS n'est stockée dans GitHub.
3. **Variables du dépôt** (Settings > Secrets and variables > Actions > Variables) :
   `AWS_ROLE_ARN`, `AWS_REGION`, puis `EKS_CLUSTER` quand le cluster existe.
4. **Environnements GitHub** `staging` et `production` ; sur `production`, ajouter des
   *Required reviewers* pour la validation manuelle.

Tant que `AWS_ROLE_ARN` est vide, la CI construit les images sans les pousser ; tant que
`EKS_CLUSTER` est vide, elle ne déploie pas.

Les étapes 1 et 2, le cluster EKS, RDS, le bucket S3 et Kafka seront décrits en Terraform (étape suivante).

## Ce que le chart attend dans le cluster

- Un **Secret** `tournees-backend` (jamais dans Git) :

  ```bash
  kubectl -n tournees-staging create secret generic tournees-backend \
    --from-literal=SPRING_DATASOURCE_PASSWORD=… \
    --from-literal=TOURNEES_STOCKAGE_UTILISATEUR=… \
    --from-literal=TOURNEES_STOCKAGE_MOTDEPASSE=… \
    --from-literal=MAIL_USERNAME=… --from-literal=MAIL_PASSWORD=… \
    --from-literal=BREVO_API_KEY=… --from-literal=ANTHROPIC_API_KEY=…
  ```

- PostgreSQL (RDS), Kafka, Keycloak et un bucket S3 joignables aux adresses de
  `values-<environnement>.yaml` (les valeurs `À-REMPLIR`).
- L'**AWS Load Balancer Controller** pour l'ingress `alb` (ou `ingress.className: nginx` ailleurs).
- Dans Keycloak, le client `back-office` doit autoriser `https://<domaine>/*` en redirection ;
  le client `dev-cli` et les comptes de démo ne doivent pas exister en production.
