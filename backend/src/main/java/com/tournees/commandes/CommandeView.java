package com.tournees.commandes;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Vue d'une commande exposée par l'API et aux autres modules.
 */
public record CommandeView(
    UUID id,
    UUID clientId,
    String clientNom,
    String adresse,
    LocalDate dateLivraison,
    LocalTime debutCreneau,
    LocalTime finCreneau,
    StatutCommande statut,
    SourceCommande source,
    String notes,
    String clientEmail,
    String clientTelephone) {

    static CommandeView of(Commande commande, Client client) {
        return new CommandeView(
            commande.getId(),
            client.getId(),
            client.getNom(),
            client.getAdresse(),
            commande.getDateLivraison(),
            commande.getDebutCreneau(),
            commande.getFinCreneau(),
            commande.getStatut(),
            commande.getSource(),
            commande.getNotes(),
            client.getEmail(),
            client.getTelephone());
    }
}
