# Déploiement local sur minikube

Le **même chart Helm** que la production, sur un cluster Kubernetes local et gratuit.

```text
Navigateur ──► localhost:4400 ──► ingress nginx ──► tournees-web      (back-office)
                                               └──► tournees-backend  (/api)
                                                        │
                    dans le cluster : Kafka ◄───────────┤
   sur le PC (docker compose) : Postgres, Keycloak, MinIO, Mailpit ◄─ host.minikube.internal
```

- Base dédiée `tournees_minikube` (créée par le script), séparée de celle du développement.
- Kafka tourne dans le cluster : celui de docker compose n'annonce que `localhost`.
- Le navigateur se connecte au Keycloak de docker compose (`localhost:8081`), qui doit
  autoriser la redirection vers `http://localhost:4400` (fait par le script).

## Première fois

```bash
cd infra && docker compose up -d && cd ..
minikube start -p tournees --driver=docker --cpus=4 --memory=4096
minikube -p tournees addons enable ingress
```

Le profil `tournees` utilise le pilote Docker : pas de VirtualBox ni de sudo.

## Déployer (et redéployer après chaque modification)

```bash
./deploy/minikube/installer.sh
kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 4400:80
```

Puis http://localhost:4400 (gérant de démo : `gerant@demo.fr` / `demo`).
Le script reconstruit les images, les charge dans minikube et met à jour la release Helm.
Sans Helm installé, il le lance dans un conteneur Docker.

## Observer

```bash
kubectl -n tournees get pods                        # état des pods
kubectl -n tournees logs -f deploy/tournees-backend # journaux du backend
kubectl -n tournees describe pod <nom>              # événements (sondes, redémarrages)
helm -n tournees history tournees                   # versions déployées
helm -n tournees rollback tournees 1                # revenir à la version 1
minikube -p tournees dashboard                      # interface web de Kubernetes
```

## Arrêter ou supprimer

```bash
minikube -p tournees stop      # garde le cluster
minikube -p tournees delete    # supprime tout (la base tournees_minikube reste dans Postgres)
```

L'import IA n'est pas configuré dans ce cluster (pas de clé `ANTHROPIC_API_KEY` dans le Secret).
