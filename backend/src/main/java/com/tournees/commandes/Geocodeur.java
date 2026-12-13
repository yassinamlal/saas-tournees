package com.tournees.commandes;

import java.util.Optional;

/**
 * Transforme une adresse en coordonnées GPS. L'implémentation réelle interroge la Géoplateforme
 * de l'IGN ({@link GeoplateformeGeocodeur}) ; les tests la remplacent par une doublure.
 */
public interface Geocodeur {

    /** @return la position, ou vide si l'adresse est introuvable ou le service indisponible */
    Optional<Position> localiser(String adresse);

    record Position(double latitude, double longitude) {
    }
}
