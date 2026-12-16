package com.tournees.notifications;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.tournees.notifications.EmailClient.PieceJointe;
import org.springframework.web.util.HtmlUtils;

/** Rédaction des e-mails envoyés aux clients livrés (texte brut et HTML). */
final class Messages {

    static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm");

    private Messages() {
    }

    /** « Votre livraison est prévue lundi 14 décembre vers 10:30 ». */
    static EmailClient livraisonPrevue(String destinataire, String entreprise, String client, String adresse,
                                       LocalDate date, Instant eta, LocalTime debutCreneau, LocalTime finCreneau,
                                       String lienSuivi) {
        String quand = JOUR.format(date);
        String heure = eta != null ? " vers " + HEURE.format(eta.atZone(PARIS)) : "";
        String creneau = creneau(debutCreneau, finCreneau);
        List<String> lignes = new ArrayList<>();
        lignes.add("Bonjour " + client + ",");
        lignes.add(entreprise + " vous livrera " + quand + heure + ".");
        if (creneau != null) {
            lignes.add("Créneau demandé : " + creneau + ".");
        }
        lignes.add("Adresse de livraison : " + adresse);
        lignes.add("Vous recevrez un e-mail dès que la livraison sera faite.");
        return email(destinataire, entreprise, "Livraison prévue " + quand + heure, lignes, lienSuivi, null);
    }

    /** « Votre commande a été livrée », avec la photo prise par le chauffeur. */
    static EmailClient livree(String destinataire, String entreprise, String client, String adresse,
                              Instant livreLe, String nomReceptionnaire, PieceJointe photo) {
        var moment = livreLe.atZone(PARIS);
        List<String> lignes = new ArrayList<>();
        lignes.add("Bonjour " + client + ",");
        lignes.add("Votre commande " + entreprise + " a été livrée " + JOUR.format(moment) + " à "
            + HEURE.format(moment) + ".");
        if (nomReceptionnaire != null && !nomReceptionnaire.isBlank()) {
            lignes.add("Reçue par : " + nomReceptionnaire + ".");
        }
        lignes.add("Adresse : " + adresse);
        if (photo != null) {
            lignes.add("La photo prise par notre chauffeur à la livraison est jointe à cet e-mail.");
        }
        return email(destinataire, entreprise, "Votre commande a été livrée", lignes, null, photo);
    }

    /**
     * Passage sans livraison. Seuls les cas qui demandent une action du client sont annoncés ;
     * renvoie null pour les autres (refus : le client le sait déjà ; autre : à voir par le gérant).
     */
    static EmailClient echec(String destinataire, String entreprise, String client, String adresse, String type,
                             Instant horodatage) {
        var moment = horodatage.atZone(PARIS);
        String passage = "Notre chauffeur est passé " + JOUR.format(moment) + " à " + HEURE.format(moment);
        List<String> lignes = new ArrayList<>();
        lignes.add("Bonjour " + client + ",");
        switch (type) {
            case "CLIENT_ABSENT" -> {
                lignes.add(passage + " au " + adresse + ", mais n'a trouvé personne pour recevoir la livraison.");
                lignes.add(entreprise + " va vous recontacter pour convenir d'une nouvelle livraison.");
            }
            case "ADRESSE_INTROUVABLE" -> {
                lignes.add(passage + " mais n'a pas trouvé l'adresse : " + adresse + ".");
                lignes.add("Merci de contacter " + entreprise + " pour préciser l'adresse ou un point de repère.");
            }
            default -> {
                return null;
            }
        }
        return email(destinataire, entreprise, "Livraison non effectuée", lignes, null, null);
    }

    static String creneau(LocalTime debut, LocalTime fin) {
        if (debut != null && fin != null) return HEURE.format(debut) + " – " + HEURE.format(fin);
        if (fin != null) return "avant " + HEURE.format(fin);
        if (debut != null) return "après " + HEURE.format(debut);
        return null;
    }

    /** @param lienSuivi nul : pas de lien vers la page de suivi */
    private static EmailClient email(String destinataire, String entreprise, String sujet, List<String> lignes,
                                     String lienSuivi, PieceJointe pieceJointe) {
        String signature = "— " + entreprise;
        String suivi = lienSuivi == null ? "" : "\n\nSuivre ma livraison en direct : " + lienSuivi;
        String texte = String.join("\n\n", lignes) + suivi + "\n\n" + signature
            + "\n\nCet e-mail est envoyé automatiquement, merci de ne pas y répondre.";
        StringBuilder html = new StringBuilder("""
            <!DOCTYPE html><html lang="fr"><body style="font-family:Arial,sans-serif;color:#1d2430;line-height:1.5">
            """);
        for (String ligne : lignes) {
            html.append("<p>").append(HtmlUtils.htmlEscape(ligne)).append("</p>\n");
        }
        if (lienSuivi != null) {
            html.append("<p><a href=\"").append(HtmlUtils.htmlEscape(lienSuivi))
                .append("\" style=\"display:inline-block;background:#2563eb;color:#fff;padding:10px 18px;")
                .append("border-radius:6px;text-decoration:none\">Suivre ma livraison en direct</a></p>\n");
        }
        html.append("<p>").append(HtmlUtils.htmlEscape(signature)).append("</p>\n")
            .append("<p style=\"color:#5b6676;font-size:12px\">Cet e-mail est envoyé automatiquement, ")
            .append("merci de ne pas y répondre.</p>\n</body></html>");
        return new EmailClient(destinataire, entreprise, sujet + " – " + entreprise, texte, html.toString(),
            pieceJointe);
    }
}
