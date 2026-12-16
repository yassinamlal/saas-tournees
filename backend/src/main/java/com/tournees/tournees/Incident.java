package com.tournees.tournees;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "incident")
class Incident {

    public enum Type {
        CLIENT_ABSENT,
        REFUS,
        ADRESSE_INTROUVABLE,
        AUTRE
    }

    @Id
    private UUID id;

    @Column(name = "stop_id")
    private UUID arretId;

    @Enumerated(EnumType.STRING)
    private Type type;

    private String commentaire;
    private String transcription;
    private Instant horodatage;

    protected Incident() {
    }

    Incident(UUID arretId, Type type, String commentaire, Instant horodatage) {
        this.id = UUID.randomUUID();
        this.arretId = arretId;
        this.type = type;
        this.commentaire = commentaire;
        this.horodatage = horodatage;
    }

    UUID getArretId() {
        return arretId;
    }

    Type getType() {
        return type;
    }

    String getCommentaire() {
        return commentaire;
    }

    Instant getHorodatage() {
        return horodatage;
    }
}
