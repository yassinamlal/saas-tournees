package com.tournees.optimisation.solveur;

/** Trajets entre les points (0 = dépôt, puis une ligne par visite). */
public record Matrice(long[][] tableauSecondes, long[][] tableauMetres) {

    public long secondes(int de, int vers) {
        return tableauSecondes[de][vers];
    }

    public long metres(int de, int vers) {
        return tableauMetres[de][vers];
    }
}
