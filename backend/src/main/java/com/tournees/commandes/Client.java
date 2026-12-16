package com.tournees.commandes;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Le client livré (un restaurant, un chantier, ...), pas l'entreprise cliente du SaaS.
 */
@Entity
@Table(name = "customer")
public class Client {

    @Id
    private UUID id;
    private UUID tenantId;
    private String nom;
    private String adresse;
    private Double latitude;
    private Double longitude;
    private String consignes;
    private int tempsServiceMinutes = 10;
    private String email;
    private String telephone;

    protected Client() {
    }

    Client(UUID tenantId, String nom, String adresse, Double latitude, Double longitude) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.nom = nom;
        this.adresse = adresse;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    /** Une nouvelle commande avec un e-mail met à jour celui du client. */
    void definirEmail(String email) {
        this.email = email;
    }

    /** Une nouvelle commande avec un numéro met à jour celui du client. */
    void definirTelephone(String telephone) {
        this.telephone = telephone;
    }

    void localiser(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    boolean estLocalise() {
        return latitude != null && longitude != null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getNom() {
        return nom;
    }

    public String getAdresse() {
        return adresse;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public String getConsignes() {
        return consignes;
    }

    public int getTempsServiceMinutes() {
        return tempsServiceMinutes;
    }

    public String getEmail() {
        return email;
    }

    public String getTelephone() {
        return telephone;
    }
}
