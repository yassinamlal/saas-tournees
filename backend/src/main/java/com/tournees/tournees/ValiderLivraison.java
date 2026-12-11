package com.tournees.tournees;

import java.time.Instant;

/**
 * Preuve de livraison envoyée par l'app chauffeur.
 *
 * @param horodatage heure de livraison mesurée sur le téléphone (peut précéder la synchronisation
 *                   si le chauffeur était hors ligne) ; l'heure du serveur est utilisée si absente
 * @param photoCle   clé du fichier dans MinIO, après envoi par URL pré-signée
 */
public record ValiderLivraison(
    Instant horodatage,
    String photoCle,
    String signatureCle,
    String nomReceptionnaire,
    String commentaire,
    Double latitude,
    Double longitude) {

    boolean aUnePreuve() {
        return estRenseigne(photoCle) || estRenseigne(signatureCle);
    }

    private static boolean estRenseigne(String valeur) {
        return valeur != null && !valeur.isBlank();
    }
}
