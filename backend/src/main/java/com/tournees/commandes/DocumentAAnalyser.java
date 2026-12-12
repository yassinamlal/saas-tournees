package com.tournees.commandes;

/**
 * Ce que le gérant envoie à l'import IA : un texte collé (corps d'e-mail, message), un fichier
 * (PDF, photo, texte), ou les deux.
 *
 * @param texte    texte collé, ou null
 * @param fichier  contenu du fichier, ou null
 * @param typeMime type du fichier (application/pdf, image/jpeg, text/plain…), ou null
 */
public record DocumentAAnalyser(String texte, byte[] fichier, String typeMime) {

    public boolean aDuTexte() {
        return texte != null && !texte.isBlank();
    }

    public boolean aUnFichier() {
        return fichier != null && fichier.length > 0;
    }
}
