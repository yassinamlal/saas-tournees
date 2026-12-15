package com.tournees.notifications;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Trace d'une notification envoyée ; sa clé unique empêche les doublons. */
@Entity
@Table(name = "notification")
class Notification {

    enum Type { LIVRAISON_PREVUE, LIVREE, ECHEC }

    @Id
    private UUID id;
    private UUID tenantId;
    private String cle;
    @Enumerated(EnumType.STRING)
    private Type type;
    private String destinataire;
    private Instant envoyeeLe;

    protected Notification() {
    }

    Notification(UUID tenantId, String cle, Type type, String destinataire, Instant envoyeeLe) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.cle = cle;
        this.type = type;
        this.destinataire = destinataire;
        this.envoyeeLe = envoyeeLe;
    }

    /** Une seule notification de chaque type par arrêt (ou par commande pour l'annonce). */
    static String cle(Type type, UUID id) {
        return type + ":" + id;
    }
}
