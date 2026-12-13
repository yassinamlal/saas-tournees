#!/usr/bin/env bash
# Télécharge une région OpenStreetMap et la prépare pour OSRM (profil voiture).
#
#   ./infra/osrm/preparer-carte.sh                 # Rhône-Alpes (par défaut)
#   ./infra/osrm/preparer-carte.sh ile-de-france
#
# Régions : https://download.geofabrik.de/europe/france.html (nom de la page, sans « -latest.osm.pbf »).
# Compter quelques minutes et 2 à 4 Go de mémoire pour une région ; la France entière demande
# plus de 16 Go de mémoire.
set -euo pipefail

REGION="${1:-rhone-alpes}"
IMAGE="ghcr.io/project-osrm/osrm-backend:v26.4.0"
DOSSIER="$(cd "$(dirname "$0")" && pwd)/data"
URL="https://download.geofabrik.de/europe/france/${REGION}-latest.osm.pbf"

mkdir -p "$DOSSIER"
echo "Téléchargement de ${URL}…"
curl -fL --progress-bar -o "$DOSSIER/region.osm.pbf" "$URL"

echo "Préparation (extraction, partition, personnalisation)…"
docker run --rm -t -v "$DOSSIER:/data" "$IMAGE" osrm-extract -p /opt/car.lua /data/region.osm.pbf
docker run --rm -t -v "$DOSSIER:/data" "$IMAGE" osrm-partition /data/region.osrm
docker run --rm -t -v "$DOSSIER:/data" "$IMAGE" osrm-customize /data/region.osrm

echo "Carte prête. Lance OSRM avec : docker compose -f infra/docker-compose.yml --profile osrm up -d"
