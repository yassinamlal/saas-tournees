package com.tournees.tournees;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/**
 * Heure d'arrivée estimée d'un arrêt, recalculée pendant la tournée.
 *
 * <p>L'heure prévue par l'optimisation est décalée du retard (ou de l'avance) constaté au
 * dernier arrêt terminé : si le chauffeur a livré l'arrêt 3 avec 20 minutes de retard, les
 * arrêts suivants sont annoncés 20 minutes plus tard. Une estimation déjà passée devient
 * « maintenant » : le client sait que le chauffeur est imminent.
 */
final class EstimationArrivee {

    /** Un arrêt de la tournée vu par l'estimation. termineLe : heure de livraison ou d'incident. */
    record Etape(int rang, Instant eta, Instant termineLe) {
        boolean terminee() {
            return termineLe != null;
        }
    }

    private EstimationArrivee() {
    }

    static Instant estimer(Etape arret, List<Etape> tournee, Instant maintenant) {
        if (arret.eta() == null || arret.terminee()) {
            return null;
        }
        Duration decalage = tournee.stream()
            .filter(e -> e.terminee() && e.eta() != null)
            .max(Comparator.comparingInt(Etape::rang))
            .map(e -> Duration.between(e.eta(), e.termineLe()))
            .orElse(Duration.ZERO);
        Instant estimee = arret.eta().plus(decalage);
        return estimee.isBefore(maintenant) ? maintenant : estimee;
    }
}
