package com.tournees.tournees;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;

/**
 * @param type CLIENT_ABSENT, REFUS, ADRESSE_INTROUVABLE ou AUTRE
 */
public record DeclarerIncident(
    @NotBlank String type,
    String commentaire,
    Instant horodatage) {
}
