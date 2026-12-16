package com.tournees.commandes;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;

/**
 * Commandes proposées par l'import IA, à relire par le gérant. Rien n'est créé tant qu'il
 * n'a pas confirmé (voir {@link CommandeService#confirmerImportIa}).
 *
 * @param commandes une proposition par livraison trouvée dans le document
 * @param remarques remarques générales de l'IA sur le document
 */
public record PropositionImportIa(List<CommandeProposee> commandes, List<String> remarques) {

    /**
     * @param complete faux s'il manque une information obligatoire (client, adresse, date) ou si
     *                 une valeur est invalide : le gérant doit compléter avant de confirmer
     * @param alertes  points à vérifier, venant de l'IA ou des contrôles du serveur
     */
    public record CommandeProposee(
        String clientNom,
        String adresse,
        LocalDate dateLivraison,
        LocalTime debutCreneau,
        LocalTime finCreneau,
        String notes,
        String clientEmail,
        String clientTelephone,
        boolean complete,
        List<String> alertes) {
    }

    private static final DateTimeFormatter DATE_ISO =
        DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("H:mm");

    /**
     * Convertit la réponse brute de l'IA en vérifiant chaque valeur : on ne fait pas confiance
     * au format renvoyé, et une valeur illisible devient une alerte plutôt qu'une erreur.
     */
    static PropositionImportIa depuis(ExtractionIa extraction, LocalDate aujourdhui) {
        List<CommandeProposee> commandes = new ArrayList<>();
        for (ExtractionIa.CommandeExtraite brute : nonNul(extraction.commandes())) {
            if (brute != null) {
                commandes.add(convertir(brute, aujourdhui));
            }
        }
        List<String> remarques = nonNul(extraction.remarques()).stream()
            .filter(r -> r != null && !r.isBlank())
            .toList();
        return new PropositionImportIa(commandes, remarques);
    }

    private static CommandeProposee convertir(ExtractionIa.CommandeExtraite brute, LocalDate aujourdhui) {
        List<String> alertes = new ArrayList<>();
        nonNul(brute.alertes()).stream().filter(a -> a != null && !a.isBlank()).forEach(alertes::add);
        boolean complete = true;

        String client = texte(brute.clientNom());
        if (client == null) {
            alertes.add("Nom du client manquant");
            complete = false;
        } else if (client.length() > 200) {
            alertes.add("Nom du client trop long (200 caractères maximum)");
            complete = false;
        }

        String adresse = texte(brute.adresse());
        if (adresse == null) {
            alertes.add("Adresse de livraison manquante");
            complete = false;
        } else if (adresse.length() > 500) {
            alertes.add("Adresse trop longue (500 caractères maximum)");
            complete = false;
        }

        LocalDate date = null;
        String dateTexte = texte(brute.dateLivraison());
        if (dateTexte == null) {
            alertes.add("Date de livraison manquante");
            complete = false;
        } else {
            try {
                date = LocalDate.parse(dateTexte, DATE_ISO);
                if (date.isBefore(aujourdhui)) {
                    alertes.add("La date de livraison est passée");
                }
            } catch (DateTimeParseException e) {
                alertes.add("Date de livraison illisible : " + dateTexte);
                complete = false;
            }
        }

        LocalTime debut = heure(brute.debutCreneau(), "début", alertes);
        LocalTime fin = heure(brute.finCreneau(), "fin", alertes);
        if (debut != null && fin != null && !debut.isBefore(fin)) {
            alertes.add("Le début du créneau doit être avant la fin");
            debut = null;
            fin = null;
        }

        String email = AdresseEmail.normaliser(texte(brute.clientEmail()));
        if (email != null && !AdresseEmail.estValide(email)) {
            alertes.add("Adresse e-mail illisible « " + email + " » : non reprise");
            email = null;
        }
        String telephoneLu = texte(brute.clientTelephone());
        String telephone = NumeroTelephone.normaliserOuNull(telephoneLu);
        if (telephoneLu != null && telephone == null) {
            alertes.add("Numéro de téléphone illisible « " + telephoneLu + " » : non repris");
        }
        return new CommandeProposee(client, adresse, date, debut, fin, texte(brute.notes()), email, telephone, complete,
            alertes);
    }

    /** Une heure illisible est ignorée (le créneau est facultatif) mais signalée. */
    private static LocalTime heure(String valeur, String nom, List<String> alertes) {
        String texte = texte(valeur);
        if (texte == null) {
            return null;
        }
        try {
            return LocalTime.parse(texte.replace('h', ':').replace('H', ':'), HEURE);
        } catch (DateTimeParseException e) {
            alertes.add("Heure de " + nom + " de créneau illisible, ignorée : " + texte);
            return null;
        }
    }

    private static String texte(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.strip();
    }

    private static <T> List<T> nonNul(List<T> liste) {
        return liste == null ? List.of() : liste;
    }
}
