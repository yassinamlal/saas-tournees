package com.tournees.commandes;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.modulith.events.Externalized;

/**
 * Publié quand une commande est prête à être planifiée.
 * Spring Modulith l'enregistre dans sa table de publication (outbox) puis l'envoie
 * dans le topic Kafka "orders.created", avec le tenantId comme clé de partition.
 */
@Externalized("orders.created::#{#this.tenantId().toString()}")
public record CommandeCreee(UUID commandeId, UUID tenantId, LocalDate dateLivraison) {
}
