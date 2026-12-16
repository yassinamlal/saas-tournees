package com.tournees.commandes;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.tournees.commandes.RapportImport.ErreurLigne;

/**
 * Lit un fichier CSV de commandes, tel qu'exporté par Excel, LibreOffice ou Google Sheets.
 *
 * <ul>
 *   <li>Séparateur détecté automatiquement : point-virgule (Excel en français) ou virgule.</li>
 *   <li>Encodage UTF-8 (avec ou sans BOM) ou Windows-1252 (ancien Excel).</li>
 *   <li>Colonnes reconnues sans tenir compte des majuscules, accents et espaces :
 *       client, adresse, date (obligatoires) ; debut, fin, notes, latitude, longitude (facultatives).</li>
 *   <li>Dates : 2026-12-15 ou 15/12/2026. Heures : 08:00, 8:00 ou 8h00.</li>
 * </ul>
 */
final class CommandeCsvParser {

    static final int MAX_LIGNES = 1000;

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");
    // STRICT : refuse le 31/02 au lieu de le transformer en 28/02
    private static final DateTimeFormatter DATE_FR =
        DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("H:mm");

    /** Nom de colonne normalisé → champ. */
    private static final Map<String, String> ALIAS = Map.ofEntries(
        Map.entry("client", "client"), Map.entry("nom", "client"), Map.entry("nom_client", "client"),
        Map.entry("adresse", "adresse"), Map.entry("adresse_livraison", "adresse"),
        Map.entry("date", "date"), Map.entry("date_livraison", "date"), Map.entry("jour", "date"),
        Map.entry("debut", "debut"), Map.entry("debut_creneau", "debut"), Map.entry("heure_debut", "debut"),
        Map.entry("fin", "fin"), Map.entry("fin_creneau", "fin"), Map.entry("heure_fin", "fin"),
        Map.entry("notes", "notes"), Map.entry("note", "notes"), Map.entry("commentaire", "notes"),
        Map.entry("consignes", "notes"),
        Map.entry("email", "email"), Map.entry("e_mail", "email"), Map.entry("mail", "email"),
        Map.entry("courriel", "email"), Map.entry("email_client", "email"),
        Map.entry("telephone", "telephone"), Map.entry("tel", "telephone"), Map.entry("portable", "telephone"),
        Map.entry("mobile", "telephone"), Map.entry("telephone_client", "telephone"),
        Map.entry("latitude", "latitude"), Map.entry("lat", "latitude"),
        Map.entry("longitude", "longitude"), Map.entry("lng", "longitude"), Map.entry("lon", "longitude"));

    record Analyse(int lignesLues, List<CreerCommande> commandes, List<ErreurLigne> erreurs) {
    }

    private CommandeCsvParser() {
    }

    static Analyse analyser(byte[] contenu) {
        List<ErreurLigne> erreurs = new ArrayList<>();
        String texte = decoder(contenu);
        if (texte.isBlank()) {
            return new Analyse(0, List.of(), List.of(new ErreurLigne(1, "Le fichier est vide")));
        }

        char separateur = detecterSeparateur(texte);
        List<LigneCsv> lignes = decouper(texte, separateur);

        // En-tête
        LigneCsv entete = lignes.get(0);
        Map<String, Integer> colonnes = new HashMap<>();
        for (int i = 0; i < entete.valeurs().size(); i++) {
            String champ = ALIAS.get(normaliser(entete.valeurs().get(i)));
            if (champ != null) {
                colonnes.putIfAbsent(champ, i);
            }
        }
        for (String obligatoire : List.of("client", "adresse", "date")) {
            if (!colonnes.containsKey(obligatoire)) {
                erreurs.add(new ErreurLigne(entete.numero(), "Colonne obligatoire manquante : " + obligatoire));
            }
        }
        if (!erreurs.isEmpty()) {
            return new Analyse(0, List.of(), erreurs);
        }

        List<LigneCsv> donnees = lignes.subList(1, lignes.size()).stream().filter(l -> !l.estVide()).toList();
        if (donnees.isEmpty()) {
            return new Analyse(0, List.of(), List.of(new ErreurLigne(entete.numero(), "Aucune commande dans le fichier")));
        }
        if (donnees.size() > MAX_LIGNES) {
            return new Analyse(donnees.size(), List.of(), List.of(new ErreurLigne(entete.numero(),
                "Trop de lignes : " + donnees.size() + " (maximum " + MAX_LIGNES + " par import)")));
        }

        List<CreerCommande> commandes = new ArrayList<>();
        for (LigneCsv ligne : donnees) {
            LecteurLigne l = new LecteurLigne(ligne, colonnes, erreurs);

            String client = l.texteObligatoire("client", 200);
            String adresse = l.texteObligatoire("adresse", 500);
            LocalDate date = l.date("date");
            LocalTime debut = l.heure("debut");
            LocalTime fin = l.heure("fin");
            Double latitude = l.nombre("latitude");
            Double longitude = l.nombre("longitude");
            String notes = l.texte("notes");
            String email = l.email("email");
            String telephone = l.telephone("telephone");

            if (debut != null && fin != null && !debut.isBefore(fin)) {
                erreurs.add(new ErreurLigne(ligne.numero(), "Le début du créneau doit être avant la fin"));
            }
            if (!l.aDesErreurs()) {
                commandes.add(new CreerCommande(client, adresse, latitude, longitude, date, debut, fin, notes, email, telephone));
            }
        }
        return new Analyse(donnees.size(), commandes, erreurs);
    }

    // ---------- Lecture d'une ligne ----------

    private static final class LecteurLigne {

        private final LigneCsv ligne;
        private final Map<String, Integer> colonnes;
        private final List<ErreurLigne> erreurs;
        private final int erreursAvant;

        LecteurLigne(LigneCsv ligne, Map<String, Integer> colonnes, List<ErreurLigne> erreurs) {
            this.ligne = ligne;
            this.colonnes = colonnes;
            this.erreurs = erreurs;
            this.erreursAvant = erreurs.size();
        }

        boolean aDesErreurs() {
            return erreurs.size() > erreursAvant;
        }

        String texte(String champ) {
            Integer index = colonnes.get(champ);
            if (index == null || index >= ligne.valeurs().size()) {
                return null;
            }
            String valeur = ligne.valeurs().get(index).strip();
            return valeur.isEmpty() ? null : valeur;
        }

        String telephone(String champ) {
            try {
                return NumeroTelephone.normaliser(texte(champ));
            } catch (IllegalArgumentException e) {
                erreur(e.getMessage());
                return null;
            }
        }

        String email(String champ) {
            String valeur = AdresseEmail.normaliser(texte(champ));
            if (valeur != null && !AdresseEmail.estValide(valeur)) {
                erreur("Adresse e-mail invalide « " + valeur + " »");
                return null;
            }
            return valeur;
        }

        String texteObligatoire(String champ, int longueurMax) {
            String valeur = texte(champ);
            if (valeur == null) {
                erreur("La colonne « " + champ + " » est vide");
            } else if (valeur.length() > longueurMax) {
                erreur("La colonne « " + champ + " » dépasse " + longueurMax + " caractères");
            }
            return valeur;
        }

        LocalDate date(String champ) {
            String valeur = texte(champ);
            if (valeur == null) {
                erreur("La date de livraison est vide");
                return null;
            }
            try {
                return valeur.contains("/") ? LocalDate.parse(valeur, DATE_FR) : LocalDate.parse(valeur);
            } catch (DateTimeParseException e) {
                erreur("Date invalide « " + valeur + " » (attendu : 15/12/2026 ou 2026-12-15)");
                return null;
            }
        }

        LocalTime heure(String champ) {
            String valeur = texte(champ);
            if (valeur == null) {
                return null;
            }
            String normalisee = valeur.toLowerCase().replace('h', ':');
            if (normalisee.endsWith(":")) {
                normalisee += "00";
            }
            if (normalisee.matches("\\d{1,2}:\\d{2}:\\d{2}")) {
                normalisee = normalisee.substring(0, normalisee.lastIndexOf(':'));
            }
            try {
                return LocalTime.parse(normalisee, HEURE);
            } catch (DateTimeParseException e) {
                erreur("Heure invalide « " + valeur + " » (attendu : 08:00 ou 8h00)");
                return null;
            }
        }

        Double nombre(String champ) {
            String valeur = texte(champ);
            if (valeur == null) {
                return null;
            }
            try {
                return Double.parseDouble(valeur.replace(',', '.'));
            } catch (NumberFormatException e) {
                erreur("Nombre invalide « " + valeur + " » dans la colonne « " + champ + " »");
                return null;
            }
        }

        private void erreur(String message) {
            erreurs.add(new ErreurLigne(ligne.numero(), message));
        }
    }

    // ---------- Découpage CSV (guillemets, retours à la ligne dans un champ) ----------

    record LigneCsv(int numero, List<String> valeurs) {
        boolean estVide() {
            return valeurs.stream().allMatch(String::isBlank);
        }
    }

    static List<LigneCsv> decouper(String texte, char separateur) {
        List<LigneCsv> lignes = new ArrayList<>();
        List<String> valeurs = new ArrayList<>();
        StringBuilder champ = new StringBuilder();
        boolean entreGuillemets = false;
        int numeroLigne = 1;
        int debutLigne = 1;

        for (int i = 0; i < texte.length(); i++) {
            char c = texte.charAt(i);
            if (entreGuillemets) {
                if (c == '"') {
                    if (i + 1 < texte.length() && texte.charAt(i + 1) == '"') {
                        champ.append('"');
                        i++;
                    } else {
                        entreGuillemets = false;
                    }
                } else {
                    if (c == '\n') {
                        numeroLigne++;
                    }
                    champ.append(c);
                }
            } else if (c == '"' && champ.isEmpty()) {
                entreGuillemets = true;
            } else if (c == separateur) {
                valeurs.add(champ.toString());
                champ.setLength(0);
            } else if (c == '\r') {
                // ignoré : le \n qui suit termine la ligne
            } else if (c == '\n') {
                valeurs.add(champ.toString());
                lignes.add(new LigneCsv(debutLigne, List.copyOf(valeurs)));
                valeurs.clear();
                champ.setLength(0);
                numeroLigne++;
                debutLigne = numeroLigne;
            } else {
                champ.append(c);
            }
        }
        if (!champ.isEmpty() || !valeurs.isEmpty()) {
            valeurs.add(champ.toString());
            lignes.add(new LigneCsv(debutLigne, List.copyOf(valeurs)));
        }
        return lignes;
    }

    // ---------- Utilitaires ----------

    static String decoder(byte[] contenu) {
        String texte;
        try {
            texte = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(contenu))
                .toString();
        } catch (CharacterCodingException e) {
            texte = new String(contenu, WINDOWS_1252);
        }
        return texte.startsWith("﻿") ? texte.substring(1) : texte;
    }

    static char detecterSeparateur(String texte) {
        int finPremiereLigne = texte.indexOf('\n');
        String premiere = finPremiereLigne < 0 ? texte : texte.substring(0, finPremiereLigne);
        long pointsVirgules = premiere.chars().filter(c -> c == ';').count();
        long virgules = premiere.chars().filter(c -> c == ',').count();
        return pointsVirgules >= virgules && pointsVirgules > 0 ? ';' : ',';
    }

    static String normaliser(String entete) {
        String sansAccents = Normalizer.normalize(entete.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sansAccents.toLowerCase().replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }
}
