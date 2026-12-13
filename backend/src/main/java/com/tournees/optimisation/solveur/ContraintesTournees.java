package com.tournees.optimisation.solveur;

import ai.timefold.solver.core.api.score.buildin.hardsoftlong.HardSoftLongScore;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.score.stream.ConstraintFactory;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;

/**
 * Règles de l'optimisation.
 * <ul>
 *   <li>Dur : livrer avant la fin du créneau (pénalité par minute de retard).</li>
 *   <li>Dur : ne pas dépasser la durée maximale d'une journée de travail.</li>
 *   <li>Souple : rouler le moins possible (pénalité par seconde de conduite).</li>
 * </ul>
 */
public class ContraintesTournees implements ConstraintProvider {

    /** Durée maximale d'une tournée, départ et retour au dépôt compris. */
    public static final long DUREE_MAX_JOURNEE = 10 * 3600;

    @Override
    public Constraint[] defineConstraints(ConstraintFactory f) {
        return new Constraint[] {retardSurCreneau(f), journeeTropLongue(f), tempsDeConduite(f)};
    }

    Constraint retardSurCreneau(ConstraintFactory f) {
        return f.forEach(Visite.class)
            .filter(v -> v.retardSecondes() > 0)
            .penalizeLong(HardSoftLongScore.ONE_HARD, v -> minutesArrondies(v.retardSecondes()))
            .asConstraint("Livraison après la fin du créneau");
    }

    Constraint journeeTropLongue(ConstraintFactory f) {
        return f.forEach(VehiculeTournee.class)
            .filter(t -> depassement(t) > 0)
            .penalizeLong(HardSoftLongScore.ONE_HARD, t -> minutesArrondies(depassement(t)))
            .asConstraint("Journée trop longue");
    }

    Constraint tempsDeConduite(ConstraintFactory f) {
        return f.forEach(VehiculeTournee.class)
            .penalizeLong(HardSoftLongScore.ONE_SOFT, VehiculeTournee::secondesDeTrajet)
            .asConstraint("Temps de conduite");
    }

    private static long depassement(VehiculeTournee t) {
        Long retour = t.retourDepot();
        return retour == null ? 0 : Math.max(0, retour - t.getDepart() - DUREE_MAX_JOURNEE);
    }

    private static long minutesArrondies(long secondes) {
        return (secondes + 59) / 60;
    }
}
