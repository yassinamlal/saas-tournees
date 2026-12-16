package com.tournees.tournees;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Indicateurs de livraison d'une période, pour le gérant.
 *
 * <p>Taux en pourcentage (0–100), nuls quand il n'y a rien à mesurer :
 * <ul>
 *   <li>réussite : livrées / (livrées + non livrées) ;</li>
 *   <li>ponctualité : livrées dans le créneau demandé / livrées qui avaient un créneau ;</li>
 *   <li>écart moyen : minutes entre l'heure prévue par l'optimisation et la livraison
 *       (positif = en retard, négatif = en avance).</li>
 * </ul>
 */
public record TableauDeBord(
    LocalDate du,
    LocalDate au,
    Indicateurs totaux,
    List<Jour> parJour,
    List<MotifEchec> echecsParMotif,
    List<Chauffeur> parChauffeur) {

    public record Indicateurs(
        int tournees,
        int arrets,
        int livrees,
        int nonLivrees,
        int enAttente,
        Double tauxReussite,
        Double ponctualite,
        Integer ecartMoyenMinutes) {
    }

    public record Jour(LocalDate date, int livrees, int nonLivrees, int enAttente) {
    }

    /** Du plus fréquent au plus rare. */
    public record MotifEchec(String motif, int nombre) {
    }

    /** Du plus actif au moins actif. */
    public record Chauffeur(UUID chauffeurId, String nom, Indicateurs indicateurs) {
    }
}
