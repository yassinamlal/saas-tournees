package com.tournees.notifications;

/**
 * Canal SMS des notifications. Le fournisseur se choisit avec {@code tournees.sms.fournisseur} :
 * {@code mailpit} (développement : le SMS arrive comme un e-mail dans Mailpit), {@code brevo}
 * (production) ou {@code aucun}.
 */
public interface EnvoiSms {

    /** Lève une exception si l'envoi échoue : l'événement Kafka sera alors retraité. */
    void envoyer(SmsClient sms);
}
