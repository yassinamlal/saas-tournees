# OSRM : temps de trajet par la route

L'optimisation des tournées a besoin du temps de trajet entre chaque paire d'arrêts. OSRM le
calcule à partir des cartes OpenStreetMap, en local et sans limite d'appels.

```bash
./infra/osrm/preparer-carte.sh                      # une fois : télécharge et prépare Rhône-Alpes
docker compose -f infra/docker-compose.yml --profile osrm up -d
curl "http://localhost:5000/table/v1/driving/4.8320,45.7578;4.8344,45.7676"   # test
```

Pour une autre région, passe son nom Geofabrik en argument (`ile-de-france`, `provence-alpes-cote-d-azur`…).
Les fichiers préparés vont dans `infra/osrm/data/`, ignoré par Git.

**Sans OSRM**, l'optimisation fonctionne quand même : les trajets sont estimés à vol d'oiseau
(× 1,3 pour les détours, à 30 km/h), et le back-office affiche un avertissement.
L'adresse d'OSRM se règle avec `tournees.osrm.url` (par défaut `http://localhost:5000`).
