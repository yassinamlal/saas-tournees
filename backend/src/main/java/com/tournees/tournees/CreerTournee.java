package com.tournees.tournees;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/**
 * Création d'une tournée. Pour le squelette, l'ordre des arrêts est celui de commandeIds ;
 * l'optimisation (POST /api/optimisation) propose l'ordre et les heures prévues.
 *
 * @param heuresPrevues facultatif : heure prévue de chaque arrêt, dans l'ordre de commandeIds
 */
public record CreerTournee(
    @NotNull LocalDate date,
    @NotNull UUID chauffeurId,
    UUID vehiculeId,
    @NotEmpty List<@NotNull UUID> commandeIds,
    List<LocalTime> heuresPrevues) {

    /** Sans heures prévues (création manuelle) : les arrêts n'ont pas d'heure d'arrivée estimée. */
    public CreerTournee(LocalDate date, UUID chauffeurId, UUID vehiculeId, List<UUID> commandeIds) {
        this(date, chauffeurId, vehiculeId, commandeIds, null);
    }
}
