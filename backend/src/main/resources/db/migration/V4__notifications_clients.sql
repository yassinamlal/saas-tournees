-- E-mail du client livré, pour le prévenir de sa livraison
ALTER TABLE customer ADD COLUMN email VARCHAR(254);

-- Notifications envoyées aux clients livrés. La clé (type + arrêt) rend l'envoi idempotent :
-- Kafka peut redélivrer un événement, le client ne reçoit pas deux fois le même e-mail.
CREATE TABLE notification (
    id            UUID PRIMARY KEY,
    tenant_id     UUID         NOT NULL REFERENCES tenant(id),
    cle           VARCHAR(100) NOT NULL UNIQUE,
    type          VARCHAR(30)  NOT NULL,      -- LIVRAISON_PREVUE, LIVREE, ECHEC
    destinataire  VARCHAR(254) NOT NULL,
    envoyee_le    TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_notification_tenant ON notification (tenant_id, envoyee_le DESC);

-- Démo : un e-mail fictif (domaine réservé .test) pour voir les notifications dans Mailpit
UPDATE customer SET email = 'contact@client-demo.test' WHERE email IS NULL;
