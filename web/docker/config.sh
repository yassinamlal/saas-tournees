#!/bin/sh
# Écrit /config.json (lu par le back-office au démarrage) à partir des variables d'environnement.
set -eu
: "${KEYCLOAK_URL:?KEYCLOAK_URL manquant, par exemple https://auth.exemple.fr/realms/tournees}"
case "$KEYCLOAK_URL" in
  *'"'* | *'\'*) echo "KEYCLOAK_URL invalide" >&2; exit 1 ;;
esac
printf '{ "keycloak": "%s" }\n' "$KEYCLOAK_URL" > /tmp/config.json
echo "config.json : keycloak = $KEYCLOAK_URL"
