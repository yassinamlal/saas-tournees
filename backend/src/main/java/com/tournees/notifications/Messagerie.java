package com.tournees.notifications;

/**
 * Canal d'envoi des notifications. L'implémentation réelle passe par SMTP
 * ({@link SmtpMessagerie}) ; un canal SMS pourra s'ajouter à côté. Les tests la remplacent.
 */
public interface Messagerie {

    /** Lève une exception si l'envoi échoue : l'événement Kafka sera alors retraité. */
    void envoyer(EmailClient email);
}
