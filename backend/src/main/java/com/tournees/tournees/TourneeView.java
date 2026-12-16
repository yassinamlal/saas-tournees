package com.tournees.tournees;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record TourneeView(
    UUID id,
    LocalDate date,
    UUID chauffeurId,
    UUID vehiculeId,
    StatutTournee statut,
    String progression,
    List<ArretView> arrets) {

    static TourneeView of(Tournee tournee) {
        List<ArretView> arrets = tournee.getArrets().stream().map(ArretView::of).toList();
        long termines = arrets.stream()
            .filter(a -> a.statut() == StatutArret.LIVRE || a.statut() == StatutArret.ECHEC)
            .count();
        return new TourneeView(tournee.getId(), tournee.getDateTournee(), tournee.getChauffeurId(),
            tournee.getVehiculeId(), tournee.getStatut(), termines + "/" + arrets.size(), arrets);
    }

    public record ArretView(
        UUID id,
        int rang,
        UUID commandeId,
        String clientNom,
        String adresse,
        LocalTime debutCreneau,
        LocalTime finCreneau,
        Instant eta,
        StatutArret statut,
        Instant livreLe,
        String jetonSuivi) {

        static ArretView of(Arret arret) {
            return new ArretView(arret.getId(), arret.getRang(), arret.getCommandeId(), arret.getClientNom(),
                arret.getAdresse(), arret.getDebutCreneau(), arret.getFinCreneau(), arret.getEta(),
                arret.getStatut(), arret.getLivreLe(), arret.getJetonSuivi());
        }
    }
}
