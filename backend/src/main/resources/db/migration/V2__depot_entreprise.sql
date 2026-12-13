-- Dépôt d'où partent et où reviennent les chauffeurs, et heure de départ des tournées.
-- Nécessaires à l'optimisation des tournées.
ALTER TABLE tenant
    ADD COLUMN depot_adresse   VARCHAR(500),
    ADD COLUMN depot_latitude  DOUBLE PRECISION,
    ADD COLUMN depot_longitude DOUBLE PRECISION,
    ADD COLUMN debut_journee   TIME NOT NULL DEFAULT '07:00';

-- Dépôt de démonstration à Lyon
UPDATE tenant
SET depot_adresse = 'Place Bellecour, 69002 Lyon', depot_latitude = 45.7578, depot_longitude = 4.8320
WHERE id = '00000000-0000-0000-0000-000000000001';
