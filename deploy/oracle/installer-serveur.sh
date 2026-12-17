#!/usr/bin/env bash
# Prépare un serveur Oracle Cloud « Always Free » (Ubuntu 24.04, ARM Ampere) pour Tournées :
# k3s, cert-manager (HTTPS Let's Encrypt), services de la plateforme (Postgres, Kafka, MinIO,
# Keycloak), Secrets et accès de déploiement pour GitHub Actions. Voir deploy/oracle/README.md.
#
# À lancer SUR LE SERVEUR, depuis une copie du dépôt :
#   DOMAINE=tournees.mon-domaine.fr EMAIL=moi@exemple.fr ./deploy/oracle/installer-serveur.sh
# Relançable : ce qui existe déjà (mots de passe, volumes, realm) est conservé.
set -euo pipefail

: "${DOMAINE:?DOMAINE manquant, par exemple tournees.mon-domaine.fr}"
: "${EMAIL:?EMAIL manquant, adresse pour les avertissements de Lets Encrypt}"
DOMAINE_AUTH="${DOMAINE_AUTH:-auth.$DOMAINE}"
NAMESPACE="${NAMESPACE:-tournees}"
racine="$(cd "$(dirname "$0")/../.." && pwd)"
export KUBECONFIG=/etc/rancher/k3s/k3s.yaml

etape() { printf '\n==> %s\n' "$*"; }
genere() { openssl rand -base64 32 | tr -d '/+=' | cut -c1-24; }

etape "Pare-feu du système : ports 80, 443 (site) et 6443 (déploiement depuis GitHub)"
# Les images Ubuntu d'Oracle refusent tout sauf SSH. Il faut AUSSI ouvrir ces ports dans la
# « Security List » du réseau (VCN), dans la console Oracle.
for port in 80 443 6443; do
  sudo iptables -C INPUT -p tcp --dport "$port" -j ACCEPT 2> /dev/null \
    || sudo iptables -I INPUT 5 -p tcp -m state --state NEW --dport "$port" -j ACCEPT
done
sudo netfilter-persistent save > /dev/null 2>&1 || echo "(règles non sauvegardées : netfilter-persistent absent)"

etape "k3s (Kubernetes léger, avec Traefik comme ingress)"
ip_publique="$(curl -fsS https://ifconfig.me || true)"
if ! command -v k3s > /dev/null; then
  curl -sfL https://get.k3s.io | sudo INSTALL_K3S_EXEC="--write-kubeconfig-mode 0640 ${ip_publique:+--tls-san $ip_publique}" sh -
  sudo chgrp "$(id -gn)" /etc/rancher/k3s/k3s.yaml
fi
until [[ "$(kubectl get nodes 2> /dev/null)" == *" Ready"* ]]; do sleep 3; done
kubectl get nodes

etape "Helm"
command -v helm > /dev/null || curl -fsSL https://raw.githubusercontent.com/helm/helm/main/scripts/get-helm-3 | bash

etape "cert-manager et émetteur Let's Encrypt"
helm repo add jetstack https://charts.jetstack.io --force-update > /dev/null
helm upgrade --install cert-manager jetstack/cert-manager --namespace cert-manager --create-namespace \
  --set crds.enabled=true --wait
kubectl apply -f - << FIN
apiVersion: cert-manager.io/v1
kind: ClusterIssuer
metadata:
  name: letsencrypt
spec:
  acme:
    server: https://acme-v02.api.letsencrypt.org/directory
    email: ${EMAIL}
    privateKeySecretRef:
      name: letsencrypt-compte
    solvers:
      - http01:
          ingress:
            ingressClassName: traefik
FIN

etape "Namespace et mots de passe (générés une seule fois, jamais affichés)"
kubectl create namespace "$NAMESPACE" --dry-run=client -o yaml | kubectl apply -f - > /dev/null
if ! kubectl -n "$NAMESPACE" get secret plateforme > /dev/null 2>&1; then
  postgres="$(genere)"; minio_utilisateur="minio-$(openssl rand -hex 4)"; minio="$(genere)"
  kubectl -n "$NAMESPACE" create secret generic plateforme \
    --from-literal=POSTGRES_PASSWORD="$postgres" \
    --from-literal=MINIO_ROOT_USER="$minio_utilisateur" \
    --from-literal=MINIO_ROOT_PASSWORD="$minio" \
    --from-literal=KEYCLOAK_ADMIN_PASSWORD="$(genere)"
  # Mêmes identifiants pour le backend ; e-mails (MAIL_USERNAME, MAIL_PASSWORD) à ajouter plus tard
  kubectl -n "$NAMESPACE" create secret generic tournees-backend \
    --from-literal=SPRING_DATASOURCE_PASSWORD="$postgres" \
    --from-literal=TOURNEES_STOCKAGE_UTILISATEUR="$minio_utilisateur" \
    --from-literal=TOURNEES_STOCKAGE_MOTDEPASSE="$minio"
fi
if [ -n "${GHCR_TOKEN:-}" ]; then
  # Images privées sur GHCR : jeton GitHub avec le droit read:packages
  kubectl -n "$NAMESPACE" create secret docker-registry ghcr --docker-server=ghcr.io \
    --docker-username="${GHCR_UTILISATEUR:?GHCR_UTILISATEUR manquant}" --docker-password="$GHCR_TOKEN" \
    --dry-run=client -o yaml | kubectl apply -f - > /dev/null
fi

etape "Plateforme : Postgres, Kafka, MinIO, Keycloak"
helm upgrade --install plateforme "$racine/deploy/helm/plateforme" --namespace "$NAMESPACE" \
  --set urlBackOffice="https://$DOMAINE" --set urlKeycloak="https://$DOMAINE_AUTH" \
  --wait --timeout 10m

etape "Comptes de démonstration : mot de passe aléatoire"
fichier_demo="$HOME/tournees-comptes-demo.txt"
if [ ! -f "$fichier_demo" ]; then
  admin="$(kubectl -n "$NAMESPACE" get secret plateforme -o jsonpath='{.data.KEYCLOAK_ADMIN_PASSWORD}' | base64 -d)"
  kc() { kubectl -n "$NAMESPACE" exec deploy/keycloak -- /opt/keycloak/bin/kcadm.sh "$@"; }
  kc config credentials --server http://localhost:8080 --realm master --user admin --password "$admin" > /dev/null
  demo="$(genere)"
  for compte in gerant@demo.fr chauffeur@demo.fr; do
    kc set-password -r tournees --username "$compte" --new-password "$demo"
  done
  umask 077
  printf 'gerant@demo.fr et chauffeur@demo.fr : %s\n' "$demo" > "$fichier_demo"
fi

etape "Accès de déploiement pour GitHub Actions (limité au namespace $NAMESPACE)"
kubectl -n "$NAMESPACE" apply -f - > /dev/null << FIN
apiVersion: v1
kind: ServiceAccount
metadata:
  name: deploiement-github
---
apiVersion: rbac.authorization.k8s.io/v1
kind: Role
metadata:
  name: deploiement-github
rules:
  # Ressources du chart tournees, et Secrets où Helm garde l'historique des versions
  - apiGroups: ["", "apps", "networking.k8s.io", "policy", "autoscaling"]
    resources: ["deployments", "replicasets", "pods", "services", "configmaps", "secrets", "serviceaccounts",
                "ingresses", "poddisruptionbudgets", "horizontalpodautoscalers", "events"]
    verbs: ["get", "list", "watch", "create", "update", "patch", "delete"]
---
apiVersion: rbac.authorization.k8s.io/v1
kind: RoleBinding
metadata:
  name: deploiement-github
subjects:
  - kind: ServiceAccount
    name: deploiement-github
roleRef:
  apiGroup: rbac.authorization.k8s.io
  kind: Role
  name: deploiement-github
---
apiVersion: v1
kind: Secret
metadata:
  name: deploiement-github-jeton
  annotations:
    kubernetes.io/service-account.name: deploiement-github
type: kubernetes.io/service-account-token
FIN
until [ -n "$(kubectl -n "$NAMESPACE" get secret deploiement-github-jeton -o jsonpath='{.data.token}')" ]; do sleep 1; done
fichier_kubeconfig="$HOME/kubeconfig-github.yaml"
umask 077
cat > "$fichier_kubeconfig" << FIN
apiVersion: v1
kind: Config
clusters:
  - name: oracle
    cluster:
      server: https://${ip_publique:-ADRESSE-IP-PUBLIQUE}:6443
      certificate-authority-data: $(kubectl -n "$NAMESPACE" get secret deploiement-github-jeton -o jsonpath='{.data.ca\.crt}')
users:
  - name: deploiement-github
    user:
      token: $(kubectl -n "$NAMESPACE" get secret deploiement-github-jeton -o jsonpath='{.data.token}' | base64 -d)
contexts:
  - name: oracle
    context: { cluster: oracle, user: deploiement-github, namespace: ${NAMESPACE} }
current-context: oracle
FIN

affichage_ip="${ip_publique:-ADRESSE-IP-PUBLIQUE}"
cat << FIN

Serveur prêt.

1. DNS : faire pointer ${DOMAINE} et ${DOMAINE_AUTH} vers ${affichage_ip}.
2. GitHub (Settings > Secrets and variables > Actions) :
   - secret   KUBECONFIG_ORACLE : contenu de ${fichier_kubeconfig}
   - variable DOMAINE           : ${DOMAINE}
   - variable DOMAINE_AUTH      : ${DOMAINE_AUTH}
   La prochaine fusion dans main déploie l'application.
3. Mot de passe des comptes de démonstration : ${fichier_demo}
   (supprimer ce fichier après l'avoir noté)
FIN
