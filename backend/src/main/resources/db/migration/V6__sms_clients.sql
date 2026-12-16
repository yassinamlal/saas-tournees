-- Portable du client livré (format international +33…), pour le prévenir par SMS
ALTER TABLE customer ADD COLUMN telephone VARCHAR(20);

-- Canal de chaque notification envoyée : EMAIL ou SMS
ALTER TABLE notification ADD COLUMN canal VARCHAR(10) NOT NULL DEFAULT 'EMAIL';

-- Démo : un numéro de la plage réservée à la fiction (06 39 98 …), pour voir les SMS dans Mailpit
UPDATE customer SET telephone = '+33639980000' WHERE telephone IS NULL;
