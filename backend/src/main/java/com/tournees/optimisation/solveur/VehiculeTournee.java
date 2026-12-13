package com.tournees.optimisation.solveur;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.lookup.PlanningId;
import ai.timefold.solver.core.api.domain.variable.PlanningListVariable;

/** La tournée d'un chauffeur : part du dépôt, enchaîne ses visites, revient au dépôt. */
@PlanningEntity
public class VehiculeTournee {

    @PlanningId
    private UUID chauffeurId;
    private int indexDepot;
    /** Heure de départ du dépôt, en secondes depuis minuit. */
    private long depart;
    private Matrice matrice;

    @PlanningListVariable
    private List<Visite> visites = new ArrayList<>();

    public VehiculeTournee() {
    }

    public VehiculeTournee(UUID chauffeurId, int indexDepot, long depart, Matrice matrice) {
        this.chauffeurId = chauffeurId;
        this.indexDepot = indexDepot;
        this.depart = depart;
        this.matrice = matrice;
    }

    /** Temps de conduite total, retour au dépôt compris. */
    public long secondesDeTrajet() {
        return somme(matrice::secondes);
    }

    public long metres() {
        return somme(matrice::metres);
    }

    private long somme(Cout cout) {
        if (visites.isEmpty()) {
            return 0;
        }
        long total = 0;
        int precedent = indexDepot;
        for (Visite v : visites) {
            total += cout.entre(precedent, v.getIndex());
            precedent = v.getIndex();
        }
        return total + cout.entre(precedent, indexDepot);
    }

    private interface Cout {
        long entre(int de, int vers);
    }

    /** Heure de retour au dépôt, ou null si les heures ne sont pas encore calculées. */
    public Long retourDepot() {
        if (visites.isEmpty()) {
            return depart;
        }
        Visite derniere = visites.get(visites.size() - 1);
        Long departDerniere = derniere.depart();
        return departDerniere == null ? null : departDerniere + matrice.secondes(derniere.getIndex(), indexDepot);
    }

    public UUID getChauffeurId() {
        return chauffeurId;
    }

    public int getIndexDepot() {
        return indexDepot;
    }

    public long getDepart() {
        return depart;
    }

    public List<Visite> getVisites() {
        return visites;
    }

    public void setVisites(List<Visite> visites) {
        this.visites = visites;
    }

    @Override
    public String toString() {
        return "Tournée " + chauffeurId;
    }
}
