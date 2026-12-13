package com.tournees.vehicules;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Création ou modification d'un véhicule. Sans capacité, la valeur par défaut du schéma (1000 kg) s'applique.
 */
public record EnregistrerVehicule(
    @NotBlank @Size(max = 20) String immatriculation,
    @Positive Integer capaciteKg) {

    static final int CAPACITE_PAR_DEFAUT_KG = 1000;

    /** Immatriculation sans espaces superflus et en majuscules : « ab-123-cd » et « AB-123-CD » sont le même véhicule. */
    String immatriculationNormalisee() {
        return immatriculation.trim().toUpperCase(java.util.Locale.ROOT);
    }

    int capaciteOuDefaut() {
        return capaciteKg != null ? capaciteKg : CAPACITE_PAR_DEFAUT_KG;
    }
}
