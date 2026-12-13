package com.tournees;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Gestion des véhicules par le gérant : CRUD, règles, sécurité et isolation entre entreprises.
 * Nécessite Docker (Testcontainers).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class VehiculeTest {

    static final String GERANT = "11111111-1111-1111-1111-111111111111";
    static final String CHAUFFEUR = "22222222-2222-2222-2222-222222222222";
    static final String CHAUFFEUR_ID = "33333333-3333-3333-3333-333333333333";
    static final String VEHICULE_DEMO = "44444444-4444-4444-4444-444444444444";

    static final String TENANT_2 = "00000000-0000-0000-0000-000000000002";
    static final String GERANT_2 = "99999999-9999-9999-9999-999999999999";

    static final String AUJOURDHUI = LocalDate.now(ZoneId.of("Europe/Paris")).toString();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    static RequestPostProcessor gerant() {
        return jwt().jwt(j -> j.subject(GERANT)).authorities(new SimpleGrantedAuthority("ROLE_GERANT"));
    }

    static RequestPostProcessor gerant2() {
        return jwt().jwt(j -> j.subject(GERANT_2)).authorities(new SimpleGrantedAuthority("ROLE_GERANT"));
    }

    static RequestPostProcessor chauffeur() {
        return jwt().jwt(j -> j.subject(CHAUFFEUR)).authorities(new SimpleGrantedAuthority("ROLE_CHAUFFEUR"));
    }

    /** Immatriculation unique : la base est partagée entre les classes de test. */
    static String nouvelleImmatriculation() {
        return "T-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    String creerVehicule(RequestPostProcessor qui, String immatriculation) throws Exception {
        String reponse = mvc.perform(post("/api/vehicules").with(qui)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"immatriculation\": \"%s\", \"capaciteKg\": 800}".formatted(immatriculation)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.id");
    }

    @BeforeEach
    void creerDeuxiemeEntreprise() {
        jdbc.update("insert into tenant (id, nom) values (?, 'Concurrent SARL') on conflict do nothing",
            UUID.fromString(TENANT_2));
        jdbc.update("insert into app_user (id, tenant_id, email, role) values (?, ?, 'gerant2@demo.fr', 'GERANT') "
            + "on conflict do nothing", UUID.fromString(GERANT_2), UUID.fromString(TENANT_2));
    }

    // ---------- Parcours du gérant ----------

    @Nested
    @DisplayName("Parcours du gérant")
    class ParcoursGerant {

        @Test
        @DisplayName("Le gérant voit le véhicule de démo")
        void listeLeVehiculeDeDemo() throws Exception {
            mvc.perform(get("/api/vehicules").with(gerant()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')].immatriculation".formatted(VEHICULE_DEMO)).value("AB-123-CD"))
                .andExpect(jsonPath("$[?(@.id == '%s')].capaciteKg".formatted(VEHICULE_DEMO)).value(1200));
        }

        @Test
        @DisplayName("Créer, lire, modifier puis supprimer un véhicule")
        void cycleDeVie() throws Exception {
            String immat = nouvelleImmatriculation();

            String reponse = mvc.perform(post("/api/vehicules").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"immatriculation\": \"  %s \", \"capaciteKg\": 3500}".formatted(immat.toLowerCase())))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.immatriculation").value(immat))
                .andExpect(jsonPath("$.capaciteKg").value(3500))
                .andReturn().getResponse().getContentAsString();
            String id = JsonPath.read(reponse, "$.id");

            mvc.perform(get("/api/vehicules/{id}", id).with(gerant()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.immatriculation").value(immat));

            String nouvelleImmat = nouvelleImmatriculation();
            mvc.perform(put("/api/vehicules/{id}", id).with(gerant())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"immatriculation\": \"%s\", \"capaciteKg\": 2000}".formatted(nouvelleImmat)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.immatriculation").value(nouvelleImmat))
                .andExpect(jsonPath("$.capaciteKg").value(2000));

            mvc.perform(delete("/api/vehicules/{id}", id).with(gerant()))
                .andExpect(status().isNoContent());

            mvc.perform(get("/api/vehicules/{id}", id).with(gerant()))
                .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Sans capacité, le véhicule reçoit 1000 kg par défaut")
        void capaciteParDefaut() throws Exception {
            mvc.perform(post("/api/vehicules").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"immatriculation\": \"%s\"}".formatted(nouvelleImmatriculation())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.capaciteKg").value(1000));
        }

        @Test
        @DisplayName("Une tournée peut être affectée à un véhicule créé par le gérant")
        void tourneeAvecNouveauVehicule() throws Exception {
            String vehicule = creerVehicule(gerant(), nouvelleImmatriculation());
            mvc.perform(post("/api/tournees").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON).content(corpsTournee(vehicule, creerCommande())))
                .andExpect(status().isCreated());
        }
    }

    // ---------- Règles métier ----------

    @Nested
    @DisplayName("Règles métier")
    class Regles {

        @Test
        @DisplayName("Une immatriculation vide est refusée (400)")
        void immatriculationVide() throws Exception {
            mvc.perform(post("/api/vehicules").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"immatriculation\": \"  \"}"))
                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Une immatriculation de plus de 20 caractères est refusée (400)")
        void immatriculationTropLongue() throws Exception {
            mvc.perform(post("/api/vehicules").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"immatriculation\": \"ABCDEFGHIJKLMNOPQRSTU\"}"))
                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Une capacité nulle ou négative est refusée (400)")
        void capaciteInvalide() throws Exception {
            mvc.perform(post("/api/vehicules").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"immatriculation\": \"%s\", \"capaciteKg\": 0}".formatted(nouvelleImmatriculation())))
                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Deux véhicules de la même entreprise ne peuvent pas avoir la même immatriculation (409)")
        void immatriculationEnDouble() throws Exception {
            String immat = nouvelleImmatriculation();
            creerVehicule(gerant(), immat);

            mvc.perform(post("/api/vehicules").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"immatriculation\": \"%s\"}".formatted(immat.toLowerCase())))
                .andExpect(status().isConflict());

            String autre = creerVehicule(gerant(), nouvelleImmatriculation());
            mvc.perform(put("/api/vehicules/{id}", autre).with(gerant())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"immatriculation\": \"%s\"}".formatted(immat)))
                .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Garder sa propre immatriculation en modifiant la capacité est accepté")
        void modifierSansChangerImmatriculation() throws Exception {
            String immat = nouvelleImmatriculation();
            String id = creerVehicule(gerant(), immat);
            mvc.perform(put("/api/vehicules/{id}", id).with(gerant())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"immatriculation\": \"%s\", \"capaciteKg\": 1500}".formatted(immat)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capaciteKg").value(1500));
        }

        @Test
        @DisplayName("Un véhicule affecté à une tournée ne peut pas être supprimé (409)")
        void suppressionVehiculeUtilise() throws Exception {
            String vehicule = creerVehicule(gerant(), nouvelleImmatriculation());
            mvc.perform(post("/api/tournees").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON).content(corpsTournee(vehicule, creerCommande())))
                .andExpect(status().isCreated());

            mvc.perform(delete("/api/vehicules/{id}", vehicule).with(gerant()))
                .andExpect(status().isConflict());
            mvc.perform(get("/api/vehicules/{id}", vehicule).with(gerant()))
                .andExpect(status().isOk());
        }
    }

    // ---------- Sécurité ----------

    @Nested
    @DisplayName("Sécurité")
    class Securite {

        @Test
        @DisplayName("Un chauffeur ne peut ni lister ni créer de véhicule (403)")
        void chauffeurRefuse() throws Exception {
            mvc.perform(get("/api/vehicules").with(chauffeur()))
                .andExpect(status().isForbidden());
            mvc.perform(post("/api/vehicules").with(chauffeur())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"immatriculation\": \"%s\"}".formatted(nouvelleImmatriculation())))
                .andExpect(status().isForbidden());
            mvc.perform(delete("/api/vehicules/{id}", VEHICULE_DEMO).with(chauffeur()))
                .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Sans jeton l'accès est refusé (401)")
        void sansJeton() throws Exception {
            mvc.perform(get("/api/vehicules"))
                .andExpect(status().isUnauthorized());
        }
    }

    // ---------- Isolation entre entreprises ----------

    @Nested
    @DisplayName("Isolation entre entreprises (multi-tenant)")
    class IsolationMultiTenant {

        @Test
        @DisplayName("Le gérant 2 ne voit, ne modifie ni ne supprime les véhicules de l'entreprise 1 (404)")
        void vehiculeInvisible() throws Exception {
            mvc.perform(get("/api/vehicules").with(gerant2()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(VEHICULE_DEMO)).isEmpty());
            mvc.perform(get("/api/vehicules/{id}", VEHICULE_DEMO).with(gerant2()))
                .andExpect(status().isNotFound());
            mvc.perform(put("/api/vehicules/{id}", VEHICULE_DEMO).with(gerant2())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"immatriculation\": \"VOLE-1\"}"))
                .andExpect(status().isNotFound());
            mvc.perform(delete("/api/vehicules/{id}", VEHICULE_DEMO).with(gerant2()))
                .andExpect(status().isNotFound());

            mvc.perform(get("/api/vehicules/{id}", VEHICULE_DEMO).with(gerant()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.immatriculation").value("AB-123-CD"));
        }

        @Test
        @DisplayName("Deux entreprises peuvent avoir la même immatriculation")
        void memeImmatriculationAutreEntreprise() throws Exception {
            String immat = nouvelleImmatriculation();
            creerVehicule(gerant(), immat);
            creerVehicule(gerant2(), immat);
        }

        @Test
        @DisplayName("Une tournée ne peut pas utiliser le véhicule d'une autre entreprise (400)")
        void tourneeAvecVehiculeEtranger() throws Exception {
            String vehiculeEntreprise2 = creerVehicule(gerant2(), nouvelleImmatriculation());
            mvc.perform(post("/api/tournees").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON).content(corpsTournee(vehiculeEntreprise2, creerCommande())))
                .andExpect(status().isBadRequest());
        }
    }

    // ---------- Aides ----------

    String creerCommande() throws Exception {
        String corps = """
            {"clientNom": "Client véhicule %s", "adresse": "1 rue du Test", "dateLivraison": "%s"}
            """.formatted(UUID.randomUUID(), AUJOURDHUI);
        String reponse = mvc.perform(post("/api/commandes").with(gerant())
                .contentType(MediaType.APPLICATION_JSON).content(corps))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.id");
    }

    static String corpsTournee(String vehiculeId, String commandeId) {
        return """
            {"date": "%s", "chauffeurId": "%s", "vehiculeId": "%s", "commandeIds": ["%s"]}
            """.formatted(AUJOURDHUI, CHAUFFEUR_ID, vehiculeId, commandeId);
    }
}
