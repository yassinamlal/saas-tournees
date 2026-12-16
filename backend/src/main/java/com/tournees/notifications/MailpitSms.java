package com.tournees.notifications;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Développement : chaque SMS est déposé dans Mailpit comme un e-mail adressé à
 * « 33612345678@sms.test », pour le lire sans fournisseur ni téléphone.
 */
@Component
@ConditionalOnProperty(name = "tournees.sms.fournisseur", havingValue = "mailpit", matchIfMissing = true)
class MailpitSms implements EnvoiSms {

    private final JavaMailSender mails;
    private final String adresseExpediteur;

    MailpitSms(JavaMailSender mails,
               @Value("${tournees.notifications.expediteur:notifications@tournees.local}") String adresseExpediteur) {
        this.mails = mails;
        this.adresseExpediteur = adresseExpediteur;
    }

    @Override
    public void envoyer(SmsClient sms) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(adresseExpediteur);
        message.setTo(sms.destinataire().replace("+", "") + "@sms.test");
        message.setSubject("SMS de " + sms.entreprise());
        message.setText(sms.texte());
        mails.send(message);
    }
}
