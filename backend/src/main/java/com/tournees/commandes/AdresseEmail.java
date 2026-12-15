package com.tournees.commandes;

import java.util.Locale;
import java.util.regex.Pattern;

/** Vérification simple d'une adresse e-mail saisie ou importée. */
public final class AdresseEmail {

    public static final int LONGUEUR_MAX = 254;

    // Volontairement simple : quelque chose@domaine.extension, sans espace
    private static final Pattern FORME = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private AdresseEmail() {
    }

    /** L'adresse en minuscules et sans espaces autour, ou null si elle est vide. */
    public static String normaliser(String adresse) {
        if (adresse == null || adresse.isBlank()) {
            return null;
        }
        return adresse.strip().toLowerCase(Locale.ROOT);
    }

    public static boolean estValide(String adresse) {
        return adresse != null && adresse.length() <= LONGUEUR_MAX && FORME.matcher(adresse).matches();
    }
}
