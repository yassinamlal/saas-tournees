package com.tournees.commandes;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * Réponse brute de l'IA, au format imposé par le schéma JSON (structured outputs).
 * Les champs sont des chaînes : une valeur inconnue vaut "" et la conversion en types Java
 * (dates, heures) est faite et vérifiée côté serveur, dans {@link PropositionImportIa}.
 */
public record ExtractionIa(
    @JsonPropertyDescription("Une entrée par livraison à effectuer")
    List<CommandeExtraite> commandes,
    @JsonPropertyDescription("Remarques générales sur le document, en français (ex. : passage illisible, message sans commande)")
    List<String> remarques) {

    public record CommandeExtraite(
        @JsonPropertyDescription("Nom du client livré (entreprise ou personne)")
        String clientNom,
        @JsonPropertyDescription("Adresse e-mail du client livré si elle figure dans le document (pas celle de l'expéditeur du message s'il est différent du client), \"\" sinon")
        String clientEmail,
        @JsonPropertyDescription("Numéro de téléphone (portable de préférence) du client livré s'il figure dans le document, tel qu'écrit, \"\" sinon")
        String clientTelephone,
        @JsonPropertyDescription("Adresse de livraison complète, telle qu'écrite : numéro, rue, code postal, ville. \"\" si absente")
        String adresse,
        @JsonPropertyDescription("Date de livraison au format AAAA-MM-JJ, \"\" si inconnue")
        String dateLivraison,
        @JsonPropertyDescription("Début du créneau au format HH:MM sur 24 h, \"\" si aucun")
        String debutCreneau,
        @JsonPropertyDescription("Fin du créneau au format HH:MM sur 24 h, \"\" si aucune")
        String finCreneau,
        @JsonPropertyDescription("Produits, quantités et consignes de livraison (digicode, étage, contact), \"\" si rien")
        String notes,
        @JsonPropertyDescription("Points à vérifier par le gérant, en français : informations déduites, ambiguës ou manquantes")
        List<String> alertes) {
    }
}
