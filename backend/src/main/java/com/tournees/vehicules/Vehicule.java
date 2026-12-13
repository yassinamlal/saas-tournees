package com.tournees.vehicules;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Véhicule d'une entreprise cliente. Une tournée peut lui être affectée (route.vehicle_id).
 */
@Entity
@Table(name = "vehicle")
public class Vehicule {

    @Id
    private UUID id;
    private UUID tenantId;
    private String immatriculation;
    private int capaciteKg;

    protected Vehicule() {
    }

    Vehicule(UUID tenantId, String immatriculation, int capaciteKg) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.immatriculation = immatriculation;
        this.capaciteKg = capaciteKg;
    }

    void modifier(String immatriculation, int capaciteKg) {
        this.immatriculation = immatriculation;
        this.capaciteKg = capaciteKg;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getImmatriculation() {
        return immatriculation;
    }

    public int getCapaciteKg() {
        return capaciteKg;
    }
}
