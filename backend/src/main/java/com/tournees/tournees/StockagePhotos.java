package com.tournees.tournees;

import java.io.InputStream;

/**
 * Stockage des photos de preuve de livraison. L'implémentation réelle écrit dans MinIO
 * ({@link MinioStockagePhotos}) ; les tests la remplacent par une doublure.
 */
public interface StockagePhotos {

    /** Enregistre le fichier sous la clé donnée (ex. « {entreprise}/{arrêt}/{uuid}.jpg »). */
    void enregistrer(String cle, String typeContenu, long taille, InputStream contenu);

    /** Ouvre le fichier enregistré sous cette clé ; à fermer par l'appelant. 404 s'il n'existe pas. */
    FichierStocke lire(String cle);

    record FichierStocke(String typeContenu, long taille, InputStream contenu) {
    }
}
