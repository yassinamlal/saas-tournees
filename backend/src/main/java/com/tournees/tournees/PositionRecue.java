package com.tournees.tournees;

import java.time.Instant;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * Position mesurée par le téléphone du chauffeur. L'app les envoie par lots (toutes les ~30 s,
 * ou à la reconnexion après une coupure réseau).
 *
 * @param precisionMetres rayon d'incertitude donné par le téléphone, null s'il est inconnu
 * @param horodatage      heure de la mesure sur le téléphone
 */
public record PositionRecue(
    @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
    @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
    Double precisionMetres,
    @NotNull Instant horodatage) {
}
