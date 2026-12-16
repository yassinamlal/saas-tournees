-- Lien de suivi envoyé au client livré : un jeton aléatoire, impossible à deviner, par arrêt.
-- Il ouvre une page publique (sans compte) qui montre l'avancement de sa livraison.
ALTER TABLE stop ADD COLUMN jeton_suivi VARCHAR(64);
UPDATE stop SET jeton_suivi = replace(gen_random_uuid()::text, '-', '') || replace(gen_random_uuid()::text, '-', '')
WHERE jeton_suivi IS NULL;
ALTER TABLE stop ALTER COLUMN jeton_suivi SET NOT NULL;
CREATE UNIQUE INDEX ux_stop_jeton_suivi ON stop (jeton_suivi);
