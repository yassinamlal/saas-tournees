package com.tournees.notifications;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Textes des SMS : courts (un SMS fait 160 caractères, 70 avec des accents ; au-delà il est
 * facturé en plusieurs parties) et toujours signés du nom de l'entreprise en tête.
 */
final class MessagesSms {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEE d/MM", Locale.FRENCH);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm");

    private MessagesSms() {
    }

    static SmsClient livraisonPrevue(String numero, String entreprise, LocalDate date, Instant eta, String lienSuivi) {
        String heure = eta != null ? " vers " + HEURE.format(eta.atZone(Messages.PARIS)) : "";
        return new SmsClient(numero, entreprise,
            entreprise + " : livraison prévue " + JOUR.format(date) + heure + ". Suivi : " + lienSuivi);
    }

    static SmsClient livree(String numero, String entreprise, Instant livreLe, String nomReceptionnaire) {
        String recu = nomReceptionnaire == null || nomReceptionnaire.isBlank() ? "" : " (reçue par " + nomReceptionnaire + ")";
        return new SmsClient(numero, entreprise, entreprise + " : votre commande a été livrée à "
            + HEURE.format(livreLe.atZone(Messages.PARIS)) + recu + ".");
    }

    /** Null pour les échecs qu'on n'annonce pas (refus, autre), comme pour les e-mails. */
    static SmsClient echec(String numero, String entreprise, String type, Instant horodatage) {
        String heure = HEURE.format(horodatage.atZone(Messages.PARIS));
        return switch (type) {
            case "CLIENT_ABSENT" -> new SmsClient(numero, entreprise, entreprise + " : notre livreur est passé à "
                + heure + " mais n'a trouvé personne. Nous vous recontactons pour une nouvelle livraison.");
            case "ADRESSE_INTROUVABLE" -> new SmsClient(numero, entreprise, entreprise
                + " : notre livreur n'a pas trouvé votre adresse à " + heure + ". Merci de nous contacter.");
            default -> null;
        };
    }
}
