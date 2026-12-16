package com.tournees.commandes;

import java.util.regex.Pattern;

/**
 * Numéro de portable du client, au format international (E.164) attendu par les fournisseurs
 * de SMS : « 06 12 34 56 78 » devient « +33612345678 ».
 */
public final class NumeroTelephone {

    private static final Pattern INTERNATIONAL = Pattern.compile("^\\+[1-9]\\d{7,14}$");
    private static final Pattern FRANCAIS = Pattern.compile("^0[1-9]\\d{8}$");

    private NumeroTelephone() {
    }

    /**
     * Le numéro au format +33…, ou null s'il est vide.
     *
     * @throws IllegalArgumentException si ce n'est pas un numéro valable
     */
    public static String normaliser(String saisi) {
        if (saisi == null || saisi.isBlank()) {
            return null;
        }
        // Espaces, points, tirets et parenthèses sont tolérés : « 06.12.34.56.78 », « +33 (0)6 12… »
        String chiffres = saisi.strip().replaceAll("[\\s.\\-()]", "").replace("+33(0)", "+33");
        if (chiffres.startsWith("00")) {
            chiffres = "+" + chiffres.substring(2);
        }
        if (chiffres.startsWith("+330")) {
            chiffres = "+33" + chiffres.substring(4);
        }
        if (FRANCAIS.matcher(chiffres).matches()) {
            return "+33" + chiffres.substring(1);
        }
        if (INTERNATIONAL.matcher(chiffres).matches()) {
            return chiffres;
        }
        throw new IllegalArgumentException("Numéro de téléphone invalide « " + saisi.strip() + " »");
    }

    /** Comme {@link #normaliser}, mais null au lieu d'une exception. */
    public static String normaliserOuNull(String saisi) {
        try {
            return normaliser(saisi);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
