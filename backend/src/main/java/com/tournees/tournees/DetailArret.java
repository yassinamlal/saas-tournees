package com.tournees.tournees;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Fiche d'un arrêt pour le gérant : ce qui était prévu et ce qui s'est passé sur place.
 *
 * @param livraison nulle si l'arrêt n'a pas été livré
 * @param incident  nul si aucun problème n'a été signalé
 */
public record DetailArret(
    UUID id,
    UUID tourneeId,
    int rang,
    String clientNom,
    String adresse,
    StatutArret statut,
    LocalTime debutCreneau,
    LocalTime finCreneau,
    Instant eta,
    Livraison livraison,
    IncidentSignale incident) {

    /**
     * @param photo     true si une photo est disponible (GET /api/arrets/{id}/photo)
     * @param signature true si une signature est disponible (GET /api/arrets/{id}/signature)
     * @param latitude  lieu où le chauffeur a validé la livraison, nul si le téléphone ne l'a pas donné
     */
    public record Livraison(
        Instant horodatage,
        String nomReceptionnaire,
        String commentaire,
        Double latitude,
        Double longitude,
        boolean photo,
        boolean signature) {
    }

    public record IncidentSignale(String type, String commentaire, Instant horodatage) {
    }
}
