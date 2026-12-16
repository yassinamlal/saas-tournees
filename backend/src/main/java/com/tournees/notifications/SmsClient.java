package com.tournees.notifications;

/**
 * Un SMS prêt à partir.
 *
 * @param destinataire numéro au format international (+33612345678)
 * @param entreprise   nom de l'entreprise qui livre (le texte commence par lui)
 */
public record SmsClient(String destinataire, String entreprise, String texte) {
}
