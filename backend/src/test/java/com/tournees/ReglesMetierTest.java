package com.tournees;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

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
 * Règles métier, sécurité et isolation entre entreprises.
 * Nécessite Docker (Testcontainers). Dans IntelliJ : clic sur la flèche verte à côté de la classe.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ReglesMetierTest {

    static final String GERANT = "11111111-1111-1111-1111-111111111111";
    static final String CHAUFFEUR = "22222222-2222-2222-2222-222222222222";
    static final String CHAUFFEUR_ID = "33333333-3333-3333-3333-333333333333";

    // Deuxième entreprise, créée par le test d'isolation
    static final String TENANT_2 = "00000000-0000-0000-0000-000000000002";
    static final String GERANT_2 = "99999999-9999-9999-9999-999999999999";

    static final String AUJOURDHUI = LocalDate.now(ZoneId.of("Europe/Paris")).toString();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    /** MinIO n'est pas démarré pendant les tests : les fichiers ne sont pas réellement écrits. */
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.tournees.tournees.StockagePhotos stockage;

    static RequestPostProcessor gerant() {
        return jwt().jwt(j -> j.subject(GERANT)).authorities(new SimpleGrantedAuthority("ROLE_GERANT"));
    }

    static RequestPostProcessor gerant2() {
        return jwt().jwt(j -> j.subject(GERANT_2)).authorities(new SimpleGrantedAuthority("ROLE_GERANT"));
    }

    static RequestPostProcessor chauffeur() {
        return jwt().jwt(j -> j.subject(CHAUFFEUR)).authorities(new SimpleGrantedAuthority("ROLE_CHAUFFEUR"));
    }

    // ---------- Aides ----------

    /** Envoie une image pour l'arrêt, comme l'app avant de valider ; renvoie la clé à citer dans la preuve. */
    String fichierPreuve(String arretId) throws Exception {
        String reponse = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .multipart("/api/arrets/{id}/photo", arretId)
                .file(new org.springframework.mock.web.MockMultipartFile("fichier", "preuve.png", "image/png", new byte[] {1}))
                .with(chauffeur()))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.cle");
    }

    String creerCommande(RequestPostProcessor qui, String clientNom) throws Exception {
        String corps = """
            {"clientNom": "%s", "adresse": "Adresse de %s", "dateLivraison": "%s",
             "debutCreneau": "08:00", "finCreneau": "10:00"}
            """.formatted(clientNom, clientNom, AUJOURDHUI);
        String reponse = mvc.perform(post("/api/commandes").with(qui)
                .contentType(MediaType.APPLICATION_JSON).content(corps))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.id");
    }

    String corpsTournee(List<String> commandeIds) {
        String ids = commandeIds.stream().map(id -> "\"" + id + "\"").collect(Collectors.joining(","));
        return """
            {"date": "%s", "chauffeurId": "%s", "commandeIds": [%s]}
            """.formatted(AUJOURDHUI, CHAUFFEUR_ID, ids);
    }

    /** Crée une tournée et renvoie sa réponse JSON. */
    String creerTournee(List<String> commandeIds) throws Exception {
        return mvc.perform(post("/api/tournees").with(gerant())
                .contentType(MediaType.APPLICATION_JSON).content(corpsTournee(commandeIds)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
    }

    String nouvelArret() throws Exception {
        String tournee = creerTournee(List.of(creerCommande(gerant(), "Client " + UUID.randomUUID())));
        return JsonPath.read(tournee, "$.arrets[0].id");
    }

    // ---------- Parcours chauffeur ----------

    @Nested
    @DisplayName("Parcours du chauffeur")
    class ParcoursChauffeur {

        @Test
        @DisplayName("Une tournée de 3 arrêts : 1 livré, 1 en échec, progression 2/3")
        void livraisonEtIncident() throws Exception {
            String tournee = creerTournee(List.of(
                creerCommande(gerant(), "Restaurant Le Midi"),
                creerCommande(gerant(), "Brasserie du Port"),
                creerCommande(gerant(), "Café de la Gare")));
            String tourneeId = JsonPath.read(tournee, "$.id");
            String arret1 = JsonPath.read(tournee, "$.arrets[0].id");
            String arret2 = JsonPath.read(tournee, "$.arrets[1].id");

            mvc.perform(post("/api/arrets/{id}/livrer", arret1).with(chauffeur())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"photoCle\": \"%s\", \"nomReceptionnaire\": \"Paul\"}".formatted(fichierPreuve(arret1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("LIVRE"));

            mvc.perform(post("/api/arrets/{id}/incident", arret2).with(chauffeur())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"type\": \"CLIENT_ABSENT\", \"commentaire\": \"Rideau fermé\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ECHEC"));

            mvc.perform(get("/api/tournees/{id}", tourneeId).with(gerant()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.progression").value("2/3"))
                .andExpect(jsonPath("$.arrets[2].statut").value("PLANIFIE"));
        }

        @Test
        @DisplayName("Une livraison rejouée (app hors ligne) ne crée pas de deuxième preuve")
        void livraisonIdempotente() throws Exception {
            String arret = nouvelArret();
            String preuve = "{\"signatureCle\": \"%s\", \"horodatage\": \"2026-12-10T08:15:00Z\"}"
                .formatted(fichierPreuve(arret));

            for (int envoi = 0; envoi < 2; envoi++) {
                mvc.perform(post("/api/arrets/{id}/livrer", arret).with(chauffeur())
                        .contentType(MediaType.APPLICATION_JSON).content(preuve))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.livreLe").value("2026-12-10T08:15:00Z"));
            }

            Integer preuves = jdbc.queryForObject(
                "select count(*) from delivery_proof where stop_id = ?", Integer.class, UUID.fromString(arret));
            org.assertj.core.api.Assertions.assertThat(preuves).isEqualTo(1);
        }
    }

    // ---------- Règles métier ----------

    @Nested
    @DisplayName("Règles métier")
    class Regles {

        @Test
        @DisplayName("Un incident sur un arrêt déjà livré est refusé (409)")
        void incidentSurArretLivre() throws Exception {
            String arret = nouvelArret();
            mvc.perform(post("/api/arrets/{id}/livrer", arret).with(chauffeur())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"signatureCle\": \"%s\"}".formatted(fichierPreuve(arret))))
                .andExpect(status().isOk());

            mvc.perform(post("/api/arrets/{id}/incident", arret).with(chauffeur())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"type\": \"REFUS\"}"))
                .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Un type d'incident inconnu est refusé (400)")
        void typeIncidentInconnu() throws Exception {
            mvc.perform(post("/api/arrets/{id}/incident", nouvelArret()).with(chauffeur())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"type\": \"PNEU_CREVE\"}"))
                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Une commande déjà planifiée ne peut pas entrer dans une deuxième tournée (409)")
        void commandeDejaPlanifiee() throws Exception {
            String commande = creerCommande(gerant(), "Client planifié deux fois");
            creerTournee(List.of(commande));

            mvc.perform(post("/api/tournees").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON).content(corpsTournee(List.of(commande))))
                .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Une commande sans date de livraison est refusée (400)")
        void commandeSansDate() throws Exception {
            mvc.perform(post("/api/commandes").with(gerant())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"clientNom\": \"X\", \"adresse\": \"Y\"}"))
                .andExpect(status().isBadRequest());
        }
    }

    // ---------- Sécurité ----------

    @Nested
    @DisplayName("Sécurité")
    class Securite {

        @Test
        @DisplayName("Un gérant ne peut pas valider une livraison (403)")
        void gerantNePeutPasLivrer() throws Exception {
            mvc.perform(post("/api/arrets/{id}/livrer", UUID.randomUUID()).with(gerant())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"signatureCle\": \"sig/a.png\"}"))
                .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Un chauffeur ne peut pas lister les chauffeurs (403)")
        void chauffeurNePeutPasListerLesChauffeurs() throws Exception {
            mvc.perform(get("/api/chauffeurs").with(chauffeur()))
                .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Le gérant voit le chauffeur de démo")
        void gerantListeLesChauffeurs() throws Exception {
            mvc.perform(get("/api/chauffeurs").with(gerant()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nom").value("Karim Démo"));
        }
    }

    // ---------- Isolation entre entreprises ----------

    @Nested
    @DisplayName("Isolation entre entreprises (multi-tenant)")
    class IsolationMultiTenant {

        @BeforeEach
        void creerDeuxiemeEntreprise() {
            jdbc.update("insert into tenant (id, nom) values (?, 'Concurrent SARL') on conflict do nothing",
                UUID.fromString(TENANT_2));
            jdbc.update("insert into app_user (id, tenant_id, email, role) values (?, ?, 'gerant2@demo.fr', 'GERANT') "
                + "on conflict do nothing", UUID.fromString(GERANT_2), UUID.fromString(TENANT_2));
        }

        @Test
        @DisplayName("Le gérant 2 ne voit pas la tournée de l'entreprise 1 (404)")
        void tourneeInvisible() throws Exception {
            String tournee = creerTournee(List.of(creerCommande(gerant(), "Client secret")));
            String tourneeId = JsonPath.read(tournee, "$.id");

            mvc.perform(get("/api/tournees/{id}", tourneeId).with(gerant2()))
                .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Le gérant 2 ne voit pas les commandes de l'entreprise 1")
        void commandesInvisibles() throws Exception {
            creerCommande(gerant(), "Client entreprise un");

            mvc.perform(get("/api/commandes").param("date", AUJOURDHUI).with(gerant2()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.clientNom == 'Client entreprise un')]").isEmpty());
        }

        @Test
        @DisplayName("Le gérant 2 ne peut pas planifier une commande de l'entreprise 1 (400)")
        void commandeEtrangereRefusee() throws Exception {
            String commandeEntreprise1 = creerCommande(gerant(), "Client à voler");

            // Le chauffeur de démo appartient à l'entreprise 1 : la demande est refusée dès ce contrôle
            mvc.perform(post("/api/tournees").with(gerant2())
                    .contentType(MediaType.APPLICATION_JSON).content(corpsTournee(List.of(commandeEntreprise1))))
                .andExpect(status().isBadRequest());
        }
    }
}
