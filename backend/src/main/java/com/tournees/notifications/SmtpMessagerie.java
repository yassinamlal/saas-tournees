package com.tournees.notifications;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Envoi par SMTP (Mailpit en développement, un vrai fournisseur en production). */
@Component
class SmtpMessagerie implements Messagerie {

    private final JavaMailSender mails;
    private final String adresseExpediteur;

    SmtpMessagerie(JavaMailSender mails,
                   @Value("${tournees.notifications.expediteur:notifications@tournees.local}") String adresseExpediteur) {
        this.mails = mails;
        this.adresseExpediteur = adresseExpediteur;
    }

    @Override
    public void envoyer(EmailClient email) {
        try {
            MimeMessage message = mails.createMimeMessage();
            MimeMessageHelper aide = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            // « Primeurs Démo <notifications@…> » : le client reconnaît son fournisseur
            aide.setFrom(new InternetAddress(adresseExpediteur, email.nomExpediteur(), StandardCharsets.UTF_8.name()));
            aide.setTo(email.destinataire());
            aide.setSubject(email.sujet());
            aide.setText(email.texte(), email.html());
            if (email.pieceJointe() != null) {
                aide.addAttachment(email.pieceJointe().nom(), new ByteArrayResource(email.pieceJointe().contenu()),
                    email.pieceJointe().typeContenu());
            }
            mails.send(message);
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new IllegalStateException("E-mail impossible à construire pour " + email.destinataire(), e);
        }
    }
}
