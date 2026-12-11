package com.tournees.commandes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "customer_order")
public class Commande {

    @Id
    private UUID id;
    private UUID tenantId;

    @Column(name = "customer_id")
    private UUID clientId;

    private LocalDate dateLivraison;
    private LocalTime debutCreneau;
    private LocalTime finCreneau;

    @Enumerated(EnumType.STRING)
    private StatutCommande statut;

    @Enumerated(EnumType.STRING)
    private SourceCommande source;

    private BigDecimal confianceIa;
    private String notes;
    private Instant creeLe;

    protected Commande() {
    }

    Commande(UUID tenantId, UUID clientId, LocalDate dateLivraison, LocalTime debutCreneau,
             LocalTime finCreneau, SourceCommande source, String notes) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.clientId = clientId;
        this.dateLivraison = dateLivraison;
        this.debutCreneau = debutCreneau;
        this.finCreneau = finCreneau;
        this.source = source;
        this.notes = notes;
        this.statut = StatutCommande.A_PLANIFIER;
        this.creeLe = Instant.now();
    }

    void planifier() {
        if (statut != StatutCommande.A_PLANIFIER) {
            throw new IllegalStateException("La commande " + id + " n'est pas à planifier (statut " + statut + ")");
        }
        statut = StatutCommande.PLANIFIEE;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getClientId() {
        return clientId;
    }

    public LocalDate getDateLivraison() {
        return dateLivraison;
    }

    public LocalTime getDebutCreneau() {
        return debutCreneau;
    }

    public LocalTime getFinCreneau() {
        return finCreneau;
    }

    public StatutCommande getStatut() {
        return statut;
    }

    public SourceCommande getSource() {
        return source;
    }

    public BigDecimal getConfianceIa() {
        return confianceIa;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getCreeLe() {
        return creeLe;
    }
}
