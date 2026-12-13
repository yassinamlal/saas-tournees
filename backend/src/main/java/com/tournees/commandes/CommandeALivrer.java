package com.tournees.commandes;

import java.time.LocalTime;
import java.util.UUID;

/**
 * Commande à planifier, avec ce qu'il faut pour l'optimisation des tournées.
 *
 * @param latitude          nulle si l'adresse n'a pas pu être géocodée
 * @param tempsServiceMinutes temps passé sur place (déchargement, signature)
 */
public record CommandeALivrer(
    UUID id,
    String clientNom,
    String adresse,
    Double latitude,
    Double longitude,
    LocalTime debutCreneau,
    LocalTime finCreneau,
    int tempsServiceMinutes) {

    public boolean estLocalisee() {
        return latitude != null && longitude != null;
    }
}
