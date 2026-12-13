package com.tournees.optimisation.solveur;

import java.util.UUID;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.lookup.PlanningId;
import ai.timefold.solver.core.api.domain.variable.InverseRelationShadowVariable;
import ai.timefold.solver.core.api.domain.variable.PreviousElementShadowVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;

/**
 * Une commande à livrer. Les heures sont en secondes depuis minuit.
 * Timefold choisit son véhicule et sa place dans la tournée ; l'heure d'arrivée en découle.
 */
@PlanningEntity
public class Visite {

    @PlanningId
    private UUID commandeId;
    /** Ligne et colonne de ce point dans la matrice des trajets. */
    private int index;
    /** Début et fin du créneau de livraison, ou null si pas de contrainte. */
    private Long debutCreneau;
    private Long finCreneau;
    private long dureeService;
    private Matrice matrice;

    @InverseRelationShadowVariable(sourceVariableName = "visites")
    private VehiculeTournee vehicule;

    @PreviousElementShadowVariable(sourceVariableName = "visites")
    private Visite precedente;

    @ShadowVariable(supplierName = "calculerArrivee")
    private Long arrivee;

    public Visite() {
    }

    public Visite(UUID commandeId, int index, Long debutCreneau, Long finCreneau, long dureeService, Matrice matrice) {
        this.commandeId = commandeId;
        this.index = index;
        this.debutCreneau = debutCreneau;
        this.finCreneau = finCreneau;
        this.dureeService = dureeService;
        this.matrice = matrice;
    }

    @ShadowSources({"vehicule", "precedente.arrivee"})
    private Long calculerArrivee() {
        if (vehicule == null) {
            return null;
        }
        if (precedente == null) {
            return vehicule.getDepart() + matrice.secondes(vehicule.getIndexDepot(), index);
        }
        if (precedente.getArrivee() == null) {
            return null;
        }
        return precedente.depart() + matrice.secondes(precedente.index, index);
    }

    /** Si le chauffeur arrive avant le créneau, il attend son ouverture. */
    public Long debutService() {
        if (arrivee == null) {
            return null;
        }
        return debutCreneau == null ? arrivee : Math.max(arrivee, debutCreneau);
    }

    public Long depart() {
        Long debut = debutService();
        return debut == null ? null : debut + dureeService;
    }

    /** Secondes de retard sur la fin du créneau (0 si à l'heure). */
    public long retardSecondes() {
        Long debut = debutService();
        if (debut == null || finCreneau == null) {
            return 0;
        }
        return Math.max(0, debut - finCreneau);
    }

    public UUID getCommandeId() {
        return commandeId;
    }

    public int getIndex() {
        return index;
    }

    public VehiculeTournee getVehicule() {
        return vehicule;
    }

    public Visite getPrecedente() {
        return precedente;
    }

    public Long getArrivee() {
        return arrivee;
    }

    @Override
    public String toString() {
        return "Visite " + commandeId;
    }
}
