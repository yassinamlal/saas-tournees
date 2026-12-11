package com.tournees.commandes;

public enum StatutCommande {
    /** Extraite par l'IA avec une confiance trop faible : le gérant doit la valider. */
    A_VALIDER,
    A_PLANIFIER,
    PLANIFIEE,
    LIVREE,
    ANNULEE
}
