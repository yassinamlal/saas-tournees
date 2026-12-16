package com.tournees.tournees;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Base64;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "stop")
public class Arret {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id")
    private Tournee tournee;

    @Column(name = "order_id")
    private UUID commandeId;

    private int rang;
    private String clientNom;
    private String adresse;
    private LocalTime debutCreneau;
    private LocalTime finCreneau;
    private Instant eta;

    @Enumerated(EnumType.STRING)
    private StatutArret statut;

    private Instant livreLe;
    private String jetonSuivi;

    protected Arret() {
    }

    Arret(Tournee tournee, UUID commandeId, int rang, String clientNom, String adresse,
          LocalTime debutCreneau, LocalTime finCreneau, Instant eta) {
        this.id = UUID.randomUUID();
        this.tournee = tournee;
        this.commandeId = commandeId;
        this.rang = rang;
        this.clientNom = clientNom;
        this.adresse = adresse;
        this.debutCreneau = debutCreneau;
        this.finCreneau = finCreneau;
        this.eta = eta;
        this.statut = StatutArret.PLANIFIE;
        this.jetonSuivi = nouveauJeton();
    }

    /** 256 bits aléatoires en base64url : le lien de suivi ne peut pas être deviné. */
    private static String nouveauJeton() {
        byte[] octets = new byte[32];
        ALEA.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    private static final SecureRandom ALEA = new SecureRandom();

    /** @return false si l'arrêt était déjà livré (envoi rejoué par l'app hors ligne) */
    boolean livrer(Instant horodatage) {
        if (statut == StatutArret.LIVRE) {
            return false;
        }
        if (statut == StatutArret.ANNULE) {
            throw new IllegalStateException("Arrêt annulé");
        }
        statut = StatutArret.LIVRE;
        livreLe = horodatage;
        return true;
    }

    void echouer() {
        if (statut == StatutArret.LIVRE || statut == StatutArret.ANNULE) {
            throw new IllegalStateException("Impossible de déclarer un incident sur un arrêt " + statut);
        }
        statut = StatutArret.ECHEC;
    }

    public UUID getId() {
        return id;
    }

    public Tournee getTournee() {
        return tournee;
    }

    public UUID getCommandeId() {
        return commandeId;
    }

    public int getRang() {
        return rang;
    }

    public String getClientNom() {
        return clientNom;
    }

    public String getAdresse() {
        return adresse;
    }

    public LocalTime getDebutCreneau() {
        return debutCreneau;
    }

    public LocalTime getFinCreneau() {
        return finCreneau;
    }

    public Instant getEta() {
        return eta;
    }

    public StatutArret getStatut() {
        return statut;
    }

    public Instant getLivreLe() {
        return livreLe;
    }

    /** Jeton du lien de suivi public du client. */
    public String getJetonSuivi() {
        return jetonSuivi;
    }
}
