package com.tournees.commandes;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Demande de création d'une commande saisie à la main.
 * Le client livré est retrouvé par son nom et son adresse, ou créé s'il n'existe pas.
 *
 * @param clientEmail facultatif : sert à prévenir le client de sa livraison
 * @param clientTelephone facultatif : portable du client, pour le prévenir par SMS
 */
public record CreerCommande(
    @NotBlank @Size(max = 200) String clientNom,
    @NotBlank @Size(max = 500) String adresse,
    Double latitude,
    Double longitude,
    @NotNull LocalDate dateLivraison,
    LocalTime debutCreneau,
    LocalTime finCreneau,
    String notes,
    @Email @Size(max = 254) String clientEmail,
    @Size(max = 30) String clientTelephone) {
}
