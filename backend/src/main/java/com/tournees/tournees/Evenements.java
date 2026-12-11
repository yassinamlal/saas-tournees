package com.tournees.tournees;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.modulith.events.Externalized;

/**
 * Événements publiés par le module tournees.
 * Spring Modulith les enregistre dans sa table de publication (pattern outbox), dans la même
 * transaction que les données, puis les envoie dans Kafka avec le tenantId comme clé.
 */
public final class Evenements {

    private Evenements() {
    }

    @Externalized("routes.planned::#{#this.tenantId().toString()}")
    public record TourneePlanifiee(UUID tourneeId, UUID tenantId, UUID chauffeurId, LocalDate date, int nombreArrets) {
    }

    @Externalized("delivery.events::#{#this.tenantId().toString()}")
    public record LivraisonValidee(UUID arretId, UUID tourneeId, UUID commandeId, UUID tenantId, Instant livreLe) {
    }

    @Externalized("delivery.events::#{#this.tenantId().toString()}")
    public record IncidentDeclare(UUID arretId, UUID tourneeId, UUID commandeId, UUID tenantId, String type,
                                  Instant horodatage) {
    }
}
