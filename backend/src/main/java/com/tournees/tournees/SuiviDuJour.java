package com.tournees.tournees;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Ce que montre la carte de suivi du gérant pour une date : le dépôt, et pour chaque tournée
 * son chauffeur, sa dernière position GPS et ses arrêts placés sur la carte.
 *
 * @param depot nul si l'adresse du dépôt n'est pas localisée
 */
public record SuiviDuJour(LocalDate date, PointCarte depot, List<TourneeSuivie> tournees) {

    public record PointCarte(String libelle, double latitude, double longitude) {
    }

    /**
     * @param immatriculation nulle si aucun véhicule n'est affecté
     * @param position        dernière position du chauffeur ce jour-là (heure de Paris), nulle s'il n'en a pas envoyé
     */
    public record TourneeSuivie(
        UUID id,
        UUID chauffeurId,
        String chauffeurNom,
        String immatriculation,
        StatutTournee statut,
        String progression,
        Position position,
        List<ArretSuivi> arrets) {
    }

    public record Position(double latitude, double longitude, Double precisionMetres, Instant horodatage) {
    }

    /** latitude et longitude nulles si l'adresse du client n'a pas pu être localisée. */
    public record ArretSuivi(
        UUID id,
        int rang,
        String clientNom,
        String adresse,
        StatutArret statut,
        LocalTime debutCreneau,
        LocalTime finCreneau,
        Instant eta,
        Instant livreLe,
        Double latitude,
        Double longitude) {
    }
}
