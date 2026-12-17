#!/usr/bin/env bash
# Déploie l'application sur un cluster minikube local avec le chart Helm de production.
# Prérequis : infra/docker-compose.yml lancé, minikube démarré avec le profil « tournees » :
#   minikube start -p tournees --driver=docker --cpus=4 --memory=4096
#   minikube -p tournees addons enable ingress
# Relançable autant de fois que nécessaire (reconstruit les images et met à jour la release).
set -euo pipefail

racine="$(cd "$(dirname "$0")/../.." && pwd)"
profil=tournees
namespace=tournees

# Helm installé, ou à défaut lancé dans un conteneur
helm() {
  if type -P helm > /dev/null; then
    command helm "$@"
  else
    docker run --rm --network host \
      -v "$HOME/.kube:/root/.kube:ro" -v "$HOME/.minikube:$HOME/.minikube:ro" \
      -v "$racine:$racine:ro" -w "$racine" alpine/helm:3.19.0 "$@"
  fi
}

echo "==> Cluster minikube « $profil »"
minikube -p "$profil" status > /dev/null || { echo "minikube -p $profil n'est pas démarré" >&2; exit 1; }
kubectl config use-context "$profil" > /dev/null

echo "==> Images"
docker build -q -t tournees-backend:local "$racine/backend"
docker build -q -t tournees-web:local "$racine/web"
for image in tournees-backend:local tournees-web:local apache/kafka:3.9.1; do
  minikube -p "$profil" image load --overwrite=true "$image"
done

echo "==> Base tournees_minikube (Postgres de docker compose)"
base=$(docker exec tournees-postgres-1 psql -U tournees -Atc "select 1 from pg_database where datname = 'tournees_minikube'")
[ "$base" = 1 ] || docker exec tournees-postgres-1 createdb -U tournees tournees_minikube

echo "==> Keycloak : redirection vers http://localhost:4400 autorisée"
kc() { docker exec tournees-keycloak-1 /opt/keycloak/bin/kcadm.sh "$@"; }
# Compte administrateur de développement de infra/docker-compose.yml
kc config credentials --server http://localhost:8080 --realm master --user admin --password admin > /dev/null
id=$(kc get clients -r tournees -q clientId=back-office --fields id --format csv --noquotes)
kc update "clients/$id" -r tournees \
  -s 'redirectUris=["http://localhost:4200/*","http://localhost:4400/*"]' \
  -s 'webOrigins=["http://localhost:4200","http://localhost:4400"]'

echo "==> Namespace, Kafka et secret"
kubectl create namespace "$namespace" --dry-run=client -o yaml | kubectl apply -f - > /dev/null
kubectl -n "$namespace" apply -f "$racine/deploy/minikube/kafka.yaml"
# Valeurs de développement de infra/docker-compose.yml (en production : jamais dans un script)
kubectl -n "$namespace" create secret generic tournees-backend \
  --from-literal=SPRING_DATASOURCE_PASSWORD=tournees \
  --from-literal=TOURNEES_STOCKAGE_UTILISATEUR=tournees \
  --from-literal=TOURNEES_STOCKAGE_MOTDEPASSE=tournees-secret \
  --dry-run=client -o yaml | kubectl apply -f - > /dev/null
kubectl -n "$namespace" rollout status deployment/kafka --timeout=3m

echo "==> Helm"
helm upgrade --install tournees "$racine/deploy/helm/tournees" \
  --namespace "$namespace" \
  -f "$racine/deploy/minikube/values-minikube.yaml" \
  --wait --timeout 5m
# Les images ont toujours le tag « local » : on force le redémarrage pour prendre la nouvelle version
kubectl -n "$namespace" rollout restart deployment/tournees-backend deployment/tournees-web > /dev/null
kubectl -n "$namespace" rollout status deployment/tournees-backend --timeout=5m
kubectl -n "$namespace" rollout status deployment/tournees-web --timeout=2m

cat <<FIN

Déployé. Pour ouvrir le back-office sur http://localhost:4400 :
  kubectl -n ingress-nginx port-forward svc/ingress-nginx-controller 4400:80
FIN
