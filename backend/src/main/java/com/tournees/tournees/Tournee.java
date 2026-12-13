package com.tournees.tournees;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

@Entity
@Table(name = "route")
public class Tournee {

    @Id
    private UUID id;
    private UUID tenantId;
    private LocalDate dateTournee;

    @Column(name = "driver_id")
    private UUID chauffeurId;

    @Column(name = "vehicle_id")
    private UUID vehiculeId;

    @Enumerated(EnumType.STRING)
    private StatutTournee statut;

    private Instant creeLe;

    @OneToMany(mappedBy = "tournee", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("rang")
    private List<Arret> arrets = new ArrayList<>();

    protected Tournee() {
    }

    Tournee(UUID tenantId, LocalDate dateTournee, UUID chauffeurId, UUID vehiculeId) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.dateTournee = dateTournee;
        this.chauffeurId = chauffeurId;
        this.vehiculeId = vehiculeId;
        this.statut = StatutTournee.PUBLIEE;
        this.creeLe = Instant.now();
    }

    void ajouterArret(UUID commandeId, String clientNom, String adresse, LocalTime debutCreneau, LocalTime finCreneau,
                      Instant eta) {
        arrets.add(new Arret(this, commandeId, arrets.size() + 1, clientNom, adresse, debutCreneau, finCreneau, eta));
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public LocalDate getDateTournee() {
        return dateTournee;
    }

    public UUID getChauffeurId() {
        return chauffeurId;
    }

    public UUID getVehiculeId() {
        return vehiculeId;
    }

    public StatutTournee getStatut() {
        return statut;
    }

    public List<Arret> getArrets() {
        return arrets;
    }
}
