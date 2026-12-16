package com.tournees.tournees;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Ce que le client livré voit de sa livraison, par son lien de suivi (sans compte).
 * Rien sur le chauffeur (ni nom, ni position) ni sur les autres clients de la tournée.
 *
 * @param heureEstimee     heure d'arrivée estimée, recalculée avec le retard pris par la tournée ;
 *                         nulle si la livraison est terminée ou si la tournée n'a pas été optimisée
 * @param arretsAvant      livraisons restantes avant la sienne
 * @param nomReceptionnaire si livrée
 * @param motifEchec       si non livrée : CLIENT_ABSENT, ADRESSE_INTROUVABLE, REFUS, AUTRE
 */
public record SuiviClient(
    String entreprise,
    String clientNom,
    String adresse,
    LocalDate date,
    LocalTime debutCreneau,
    LocalTime finCreneau,
    Etat etat,
    Instant heureEstimee,
    int arretsAvant,
    Instant livreeLe,
    String nomReceptionnaire,
    String motifEchec,
    Instant misAJourLe) {

    public enum Etat {
        /** La tournée n'a pas commencé. */
        PREVUE,
        /** Le chauffeur a commencé sa tournée. */
        EN_ROUTE,
        LIVREE,
        NON_LIVREE,
        ANNULEE
    }
}
