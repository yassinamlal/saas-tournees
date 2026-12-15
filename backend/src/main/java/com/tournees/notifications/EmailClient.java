package com.tournees.notifications;

/**
 * Un e-mail prêt à partir.
 *
 * @param nomExpediteur nom affiché de l'expéditeur : l'entreprise qui livre
 * @param pieceJointe   nulle s'il n'y en a pas
 */
public record EmailClient(String destinataire, String nomExpediteur, String sujet, String texte, String html,
                          PieceJointe pieceJointe) {

    public record PieceJointe(String nom, String typeContenu, byte[] contenu) {
    }
}
