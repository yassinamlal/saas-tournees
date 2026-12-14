package com.tournees.tournees;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "driver_position")
class PositionChauffeur {

    @Id
    private UUID id;
    private UUID tenantId;
    @Column(name = "driver_id")
    private UUID chauffeurId;
    private double latitude;
    private double longitude;
    @Column(name = "precision_m")
    private Double precisionMetres;
    private Instant horodatage;
    private Instant recuLe;

    protected PositionChauffeur() {
    }

    PositionChauffeur(UUID tenantId, UUID chauffeurId, PositionRecue position) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.chauffeurId = chauffeurId;
        this.latitude = position.latitude();
        this.longitude = position.longitude();
        this.precisionMetres = position.precisionMetres();
        this.horodatage = position.horodatage();
        this.recuLe = Instant.now();
    }

    UUID getChauffeurId() {
        return chauffeurId;
    }

    double getLatitude() {
        return latitude;
    }

    double getLongitude() {
        return longitude;
    }

    Double getPrecisionMetres() {
        return precisionMetres;
    }

    Instant getHorodatage() {
        return horodatage;
    }
}
