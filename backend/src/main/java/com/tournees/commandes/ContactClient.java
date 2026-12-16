package com.tournees.commandes;

/**
 * Coordonnées du client livré, pour le prévenir de sa livraison.
 *
 * @param email     nul si le client n'a pas donné d'e-mail
 * @param telephone nul si le client n'a pas donné de portable ; au format +33…
 */
public record ContactClient(String nom, String adresse, String email, String telephone) {
}
