package com.tournees.commandes;

/**
 * Coordonnées du client livré, pour le prévenir de sa livraison.
 *
 * @param email nul si le client n'a pas donné d'e-mail
 */
public record ContactClient(String nom, String adresse, String email) {
}
