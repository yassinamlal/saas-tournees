package com.tournees.optimisation.solveur;

import java.util.List;

import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.score.buildin.hardsoftlong.HardSoftLongScore;

/** Le problème à résoudre et, une fois résolu, la meilleure répartition trouvée. */
@PlanningSolution
public class PlanTournees {

    @PlanningEntityCollectionProperty
    private List<VehiculeTournee> vehicules;

    @PlanningEntityCollectionProperty
    @ValueRangeProvider
    private List<Visite> visites;

    @PlanningScore
    private HardSoftLongScore score;

    public PlanTournees() {
    }

    public PlanTournees(List<VehiculeTournee> vehicules, List<Visite> visites) {
        this.vehicules = vehicules;
        this.visites = visites;
    }

    public List<VehiculeTournee> getVehicules() {
        return vehicules;
    }

    public List<Visite> getVisites() {
        return visites;
    }

    public HardSoftLongScore getScore() {
        return score;
    }
}
