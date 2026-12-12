package com.tournees.commandes;

import java.util.List;

/**
 * Résultat d'un import de commandes.
 * L'import est « tout ou rien » : s'il y a la moindre erreur, aucune commande n'est créée,
 * pour que le gérant corrige son fichier et le renvoie sans créer de doublons.
 *
 * @param lignesLues nombre de lignes de données lues (hors en-tête et lignes vides)
 * @param importees  nombre de commandes créées (0 s'il y a des erreurs)
 * @param erreurs    une entrée par problème, avec le numéro de ligne tel qu'affiché dans Excel
 */
public record RapportImport(int lignesLues, int importees, List<ErreurLigne> erreurs) {

    public record ErreurLigne(int ligne, String message) {
    }

    public boolean reussi() {
        return erreurs.isEmpty();
    }
}
