package com.tournees.notifications;

import java.text.Normalizer;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Production : SMS transactionnels de Brevo (https://developers.brevo.com/reference/sendtransacsms).
 * La clé d'API vient de la variable d'environnement BREVO_API_KEY.
 */
@Component
@ConditionalOnProperty(name = "tournees.sms.fournisseur", havingValue = "brevo")
class BrevoSms implements EnvoiSms {

    private final RestClient http;
    private final String expediteur;

    BrevoSms(RestClient.Builder builder,
             @Value("${tournees.sms.brevo.url:https://api.brevo.com}") String url,
             @Value("${tournees.sms.brevo.cle}") String cle,
             @Value("${tournees.sms.expediteur:Livraison}") String expediteur) {
        this.http = builder.baseUrl(url).defaultHeader("api-key", cle).build();
        // Brevo : 11 caractères alphanumériques au plus pour un expéditeur texte
        // « Primeurs Démo » devient « PrimeursDemo » : accents retirés, puis tout sauf lettres et chiffres
        this.expediteur = Normalizer.normalize(expediteur, Normalizer.Form.NFD).replaceAll("[^A-Za-z0-9]", "");
    }

    @Override
    public void envoyer(SmsClient sms) {
        http.post()
            .uri("/v3/transactionalSMS/sms")
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of(
                "sender", expediteur.substring(0, Math.min(11, expediteur.length())),
                // Brevo attend l'indicatif sans « + » : 33612345678
                "recipient", sms.destinataire().replace("+", ""),
                "content", sms.texte(),
                "type", "transactional"))
            .retrieve()
            .toBodilessEntity();
    }
}
