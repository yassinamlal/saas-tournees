package com.tournees.optimisation;

import java.util.List;
import java.util.Set;

/**
 * Temps et distances de trajet entre chaque paire de points. L'implémentation réelle interroge
 * OSRM ({@link OsrmCalculTrajets}) et se rabat sur une estimation à vol d'oiseau s'il ne répond pas.
 */
public interface CalculTrajets {

    Trajets calculer(List<Point> points);

    record Point(double latitude, double longitude) {
    }

    /**
     * @param secondes [i][j] = durée du trajet de i vers j
     * @param metres   [i][j] = distance par la route de i vers j
     * @param estimes  vrai si OSRM n'a pas répondu et que les valeurs sont estimées à vol d'oiseau
     * @param horsCarte indices des points loin de toute route de la carte chargée dans OSRM
     *                  (adresse hors de la région préparée) : leurs temps de trajet sont faux
     */
    record Trajets(long[][] secondes, long[][] metres, boolean estimes, Set<Integer> horsCarte) {
    }
}
