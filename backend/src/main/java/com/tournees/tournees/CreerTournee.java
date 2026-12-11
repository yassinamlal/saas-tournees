package com.tournees.tournees;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/**
 * Création d'une tournée. Pour le squelette, l'ordre des arrêts est celui de commandeIds ;
 * l'optimisation Timefold remplacera cet ordre en phase 3.
 */
public record CreerTournee(
    @NotNull LocalDate date,
    @NotNull UUID chauffeurId,
    UUID vehiculeId,
    @NotEmpty List<@NotNull UUID> commandeIds) {
}
