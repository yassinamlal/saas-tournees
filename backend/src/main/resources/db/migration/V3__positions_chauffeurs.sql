-- Positions GPS envoyées par l'app chauffeur pendant la tournée (suivi en direct, preuve de passage).
CREATE TABLE driver_position (
    id           UUID PRIMARY KEY,
    tenant_id    UUID             NOT NULL REFERENCES tenant(id),
    driver_id    UUID             NOT NULL REFERENCES driver(id),
    latitude     DOUBLE PRECISION NOT NULL,
    longitude    DOUBLE PRECISION NOT NULL,
    precision_m  DOUBLE PRECISION,
    horodatage   TIMESTAMPTZ      NOT NULL,   -- heure de la mesure sur le téléphone
    recu_le      TIMESTAMPTZ      NOT NULL DEFAULT now()
);
CREATE INDEX idx_position_driver_time ON driver_position(driver_id, horodatage DESC);
