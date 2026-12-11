-- Schéma initial du SaaS de tournées.
-- Règle : chaque table métier porte un tenant_id (entreprise cliente), directement ou via son parent.

CREATE TABLE tenant (
    id          UUID PRIMARY KEY,
    nom         VARCHAR(200) NOT NULL,
    plan        VARCHAR(50)  NOT NULL DEFAULT 'ESSAI',
    fuseau      VARCHAR(50)  NOT NULL DEFAULT 'Europe/Paris',
    cree_le     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Lien entre un compte Keycloak (identifiant "sub" du jeton) et une entreprise cliente.
CREATE TABLE app_user (
    id          UUID PRIMARY KEY,               -- = sub Keycloak
    tenant_id   UUID         NOT NULL REFERENCES tenant(id),
    email       VARCHAR(255) NOT NULL UNIQUE,
    role        VARCHAR(30)  NOT NULL           -- GERANT, CHAUFFEUR
);

CREATE TABLE driver (
    id          UUID PRIMARY KEY,
    tenant_id   UUID         NOT NULL REFERENCES tenant(id),
    user_id     UUID         UNIQUE REFERENCES app_user(id),
    nom         VARCHAR(200) NOT NULL,
    telephone   VARCHAR(30)
);

CREATE TABLE vehicle (
    id              UUID PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenant(id),
    immatriculation VARCHAR(20)  NOT NULL,
    capacite_kg     INTEGER      NOT NULL DEFAULT 1000
);

CREATE TABLE customer (
    id                   UUID PRIMARY KEY,
    tenant_id            UUID         NOT NULL REFERENCES tenant(id),
    nom                  VARCHAR(200) NOT NULL,
    adresse              VARCHAR(500) NOT NULL,
    latitude             DOUBLE PRECISION,
    longitude            DOUBLE PRECISION,
    consignes            TEXT,
    temps_service_minutes INTEGER     NOT NULL DEFAULT 10
);
CREATE INDEX idx_customer_tenant ON customer(tenant_id);

CREATE TABLE customer_order (
    id              UUID PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenant(id),
    customer_id     UUID         NOT NULL REFERENCES customer(id),
    date_livraison  DATE         NOT NULL,
    debut_creneau   TIME,
    fin_creneau     TIME,
    statut          VARCHAR(30)  NOT NULL,      -- A_VALIDER, A_PLANIFIER, PLANIFIEE, LIVREE, ANNULEE
    source          VARCHAR(30)  NOT NULL,      -- MANUELLE, CSV, EMAIL_IA
    confiance_ia    NUMERIC(3,2),
    notes           TEXT,
    cree_le         TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_order_tenant_date ON customer_order(tenant_id, date_livraison);

CREATE TABLE order_line (
    id          UUID PRIMARY KEY,
    order_id    UUID         NOT NULL REFERENCES customer_order(id) ON DELETE CASCADE,
    article     VARCHAR(200) NOT NULL,
    quantite    NUMERIC(10,2) NOT NULL,
    poids_kg    NUMERIC(10,2)
);

CREATE TABLE route (
    id          UUID PRIMARY KEY,
    tenant_id   UUID         NOT NULL REFERENCES tenant(id),
    date_tournee DATE        NOT NULL,
    driver_id   UUID         NOT NULL REFERENCES driver(id),
    vehicle_id  UUID         REFERENCES vehicle(id),
    statut      VARCHAR(30)  NOT NULL,          -- PUBLIEE, EN_COURS, TERMINEE
    cree_le     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_route_driver_date ON route(driver_id, date_tournee);

CREATE TABLE stop (
    id              UUID PRIMARY KEY,
    route_id        UUID         NOT NULL REFERENCES route(id) ON DELETE CASCADE,
    order_id        UUID         NOT NULL REFERENCES customer_order(id),
    rang            INTEGER      NOT NULL,
    client_nom      VARCHAR(200) NOT NULL,
    adresse         VARCHAR(500) NOT NULL,
    debut_creneau   TIME,
    fin_creneau     TIME,
    eta             TIMESTAMPTZ,
    statut          VARCHAR(30)  NOT NULL,      -- PLANIFIE, EN_ROUTE, LIVRE, ECHEC, ANNULE
    livre_le        TIMESTAMPTZ,
    UNIQUE (route_id, rang)
);

CREATE TABLE delivery_proof (
    id                  UUID PRIMARY KEY,
    stop_id             UUID         NOT NULL REFERENCES stop(id),
    photo_cle           VARCHAR(500),
    signature_cle       VARCHAR(500),
    nom_receptionnaire  VARCHAR(200),
    commentaire         TEXT,
    latitude            DOUBLE PRECISION,
    longitude           DOUBLE PRECISION,
    horodatage          TIMESTAMPTZ  NOT NULL
);

CREATE TABLE incident (
    id              UUID PRIMARY KEY,
    stop_id         UUID         NOT NULL REFERENCES stop(id),
    type            VARCHAR(50)  NOT NULL,      -- CLIENT_ABSENT, REFUS, ADRESSE_INTROUVABLE, AUTRE
    commentaire     TEXT,
    transcription   TEXT,
    horodatage      TIMESTAMPTZ  NOT NULL
);

-- Données de démonstration (mêmes identifiants que les utilisateurs Keycloak du realm "tournees")
INSERT INTO tenant (id, nom) VALUES
    ('00000000-0000-0000-0000-000000000001', 'Primeurs Démo');

INSERT INTO app_user (id, tenant_id, email, role) VALUES
    ('11111111-1111-1111-1111-111111111111', '00000000-0000-0000-0000-000000000001', 'gerant@demo.fr', 'GERANT'),
    ('22222222-2222-2222-2222-222222222222', '00000000-0000-0000-0000-000000000001', 'chauffeur@demo.fr', 'CHAUFFEUR');

INSERT INTO driver (id, tenant_id, user_id, nom, telephone) VALUES
    ('33333333-3333-3333-3333-333333333333', '00000000-0000-0000-0000-000000000001',
     '22222222-2222-2222-2222-222222222222', 'Karim Démo', '+33600000000');

INSERT INTO vehicle (id, tenant_id, immatriculation, capacite_kg) VALUES
    ('44444444-4444-4444-4444-444444444444', '00000000-0000-0000-0000-000000000001', 'AB-123-CD', 1200);
