package com.tournees.tenants;

import java.time.LocalTime;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * API publique du module tenants : réglages de l'entreprise cliente utiles aux autres modules.
 */
@Service
public class EntrepriseService {

    private final JdbcClient jdbc;

    EntrepriseService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Nom de l'entreprise, tel que vu par ses clients (expéditeur des notifications). */
    public String nom(UUID tenantId) {
        return jdbc.sql("SELECT nom FROM tenant WHERE id = ?")
            .param(tenantId)
            .query(String.class)
            .optional()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Entreprise introuvable"));
    }

    /**
     * Dépôt d'où partent et où reviennent les chauffeurs.
     * Latitude et longitude sont nulles tant que le dépôt n'est pas renseigné.
     */
    public Depot depot(UUID tenantId) {
        return jdbc.sql("""
                SELECT depot_adresse, depot_latitude, depot_longitude, debut_journee
                FROM tenant WHERE id = ?
                """)
            .param(tenantId)
            .query((rs, i) -> new Depot(
                rs.getString("depot_adresse"),
                (Double) rs.getObject("depot_latitude"),
                (Double) rs.getObject("depot_longitude"),
                rs.getObject("debut_journee", LocalTime.class)))
            .optional()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Entreprise introuvable"));
    }

    /**
     * @param debutJournee heure de départ des chauffeurs du dépôt
     */
    public record Depot(String adresse, Double latitude, Double longitude, LocalTime debutJournee) {

        public boolean estLocalise() {
            return latitude != null && longitude != null;
        }
    }
}
