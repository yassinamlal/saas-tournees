package com.tournees.tournees;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "delivery_proof")
class PreuveLivraison {

    @Id
    private UUID id;

    @Column(name = "stop_id")
    private UUID arretId;

    private String photoCle;
    private String signatureCle;
    private String nomReceptionnaire;
    private String commentaire;
    private Double latitude;
    private Double longitude;
    private Instant horodatage;

    protected PreuveLivraison() {
    }

    PreuveLivraison(UUID arretId, ValiderLivraison demande, Instant horodatage) {
        this.id = UUID.randomUUID();
        this.arretId = arretId;
        this.photoCle = demande.photoCle();
        this.signatureCle = demande.signatureCle();
        this.nomReceptionnaire = demande.nomReceptionnaire();
        this.commentaire = demande.commentaire();
        this.latitude = demande.latitude();
        this.longitude = demande.longitude();
        this.horodatage = horodatage;
    }
}
