package com.tournees.optimisation;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Tournées proposées par l'optimisation, à relire par le gérant. Rien n'est enregistré :
 * le back-office crée ensuite chaque tournée avec POST /api/tournees.
 *
 * @param nonPlanifiees  commandes laissées de côté (adresse introuvable…)
 * @param trajetsEstimes vrai si OSRM n'a pas répondu : temps estimés à vol d'oiseau, à prendre avec prudence
 * @param realisable     faux si des créneaux ne peuvent pas être tenus ou si une journée est trop longue
 */
public record PropositionTournees(
    LocalDate date,
    List<TourneeProposee> tournees,
    List<CommandeEcartee> nonPlanifiees,
    List<String> remarques,
    boolean trajetsEstimes,
    boolean realisable) {

    /**
     * @param vehiculeId      véhicule libre ce jour-là, proposé pour la tournée ; null s'il n'y en a plus
     * @param immatriculation immatriculation de ce véhicule, null sans véhicule
     */
    public record TourneeProposee(
        UUID chauffeurId,
        String chauffeurNom,
        UUID vehiculeId,
        String immatriculation,
        LocalTime depart,
        LocalTime retour,
        double distanceKm,
        long conduiteMinutes,
        List<ArretPropose> arrets) {

        TourneeProposee avecVehicule(UUID id, String immatriculation) {
            return new TourneeProposee(chauffeurId, chauffeurNom, id, immatriculation, depart, retour, distanceKm,
                conduiteMinutes, arrets);
        }
    }

    /**
     * @param heurePrevue   heure de début de la livraison (après une éventuelle attente de l'ouverture du créneau)
     * @param retardMinutes retard sur la fin du créneau, 0 si à l'heure
     */
    public record ArretPropose(
        UUID commandeId,
        String clientNom,
        String adresse,
        LocalTime heurePrevue,
        LocalTime debutCreneau,
        LocalTime finCreneau,
        long retardMinutes) {
    }

    public record CommandeEcartee(UUID commandeId, String clientNom, String adresse, String raison) {
    }
}
