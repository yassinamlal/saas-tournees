# Déploiement

| Élément | Fichier |
|---|---|
| Image du backend (Spring Boot, sans root, ARM + Intel) | `backend/Dockerfile` |
| Image du back-office (nginx, sans root, ARM + Intel) | `web/Dockerfile`, `web/docker/` |
| Chart Helm de l'application (backend, back-office, ingress, autoscaling) | `deploy/helm/tournees/` |
| Chart Helm de la plateforme (Postgres, Kafka, MinIO, Keycloak) pour un serveur unique | `deploy/helm/plateforme/` |
| Pipeline CI/CD | `.github/workflows/deploiement.yml` |

## Où déployer

| Cible | Coût | Guide |
|---|---|---|
| **minikube** sur le PC | Gratuit | [minikube/README.md](minikube/README.md) |
| **Oracle Cloud Always Free** + k3s (serveur ARM) | Gratuit | [oracle/README.md](oracle/README.md) |
| AWS EKS + services gérés (RDS, S3) | ~150 à 300 $/mois | `values-staging.yaml`, `values-production.yaml` (voir plus bas) |

## Le pipeline

| Événement | Ce qui se passe |
|---|---|
| Pull request | Tests ; lint des charts et construction des images si le déploiement change |
| Fusion dans `main` | Tests, images `linux/amd64` + `linux/arm64` poussées sur GitHub Container Registry (tag = SHA du commit), déploiement sur le serveur Oracle si la variable `DOMAINE` est réglée |

`helm upgrade --atomic` revient tout seul à la version précédente si les nouveaux pods ne démarrent pas.
Images : `ghcr.io/yassinamlal/tournees-backend` et `ghcr.io/yassinamlal/tournees-web`.

## Essayer les images en local

```bash
docker build -t tournees-backend:local backend
docker build -t tournees-web:local web
docker run --rm -p 8096:8080 -e KEYCLOAK_URL=http://localhost:8081/realms/tournees tournees-web:local
```

Le back-office lit l'URL de Keycloak dans `/config.json`, écrit au démarrage du conteneur à partir
de `KEYCLOAK_URL` : la même image sert partout.

## Ce que le chart de l'application attend dans le cluster

- Un **Secret** `tournees-backend` (jamais dans Git). Sur Oracle, le script d'installation le crée.

  ```bash
  kubectl -n tournees create secret generic tournees-backend \
    --from-literal=SPRING_DATASOURCE_PASSWORD=… \
    --from-literal=TOURNEES_STOCKAGE_UTILISATEUR=… \
    --from-literal=TOURNEES_STOCKAGE_MOTDEPASSE=… \
    --from-literal=MAIL_USERNAME=… --from-literal=MAIL_PASSWORD=… \
    --from-literal=BREVO_API_KEY=… --from-literal=ANTHROPIC_API_KEY=…
  ```

- PostgreSQL, Kafka, Keycloak et un stockage S3 aux adresses de `values-<cible>.yaml`.
- Dans Keycloak, le client `back-office` doit autoriser `https://<domaine>/*` en redirection ;
  le client `dev-cli` et les mots de passe `demo` ne doivent pas exister hors du PC.

## Plus tard : AWS EKS

`values-staging.yaml` et `values-production.yaml` visent EKS avec des services gérés (RDS, S3,
load balancer `alb`). Il faudra alors l'infrastructure (Terraform : VPC, EKS, RDS, S3), un rôle
IAM pris par GitHub via OIDC, et un job de déploiement par environnement dans le pipeline.
Les images GHCR fonctionnent aussi sur EKS (ou peuvent être copiées dans ECR).
