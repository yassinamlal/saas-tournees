package com.tournees.tournees;

import java.io.InputStream;

/**
 * Stockage des photos de preuve de livraison. L'implémentation réelle écrit dans MinIO
 * ({@link MinioStockagePhotos}) ; les tests la remplacent par une doublure.
 */
public interface StockagePhotos {

    /** Enregistre le fichier sous la clé donnée (ex. « {entreprise}/{arrêt}/{uuid}.jpg »). */
    void enregistrer(String cle, String typeContenu, long taille, InputStream contenu);
}
