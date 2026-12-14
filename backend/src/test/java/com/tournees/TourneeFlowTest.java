package com.tournees;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.tournees.tournees.StockagePhotos;

import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Le « squelette qui marche » : une commande saisie par le gérant devient un arrêt
 * que le chauffeur voit dans sa tournée du jour, puis valide avec une preuve.
 * Nécessite Docker (Testcontainers).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TourneeFlowTest {

    // Identifiants des données de démonstration (migration V1 et realm Keycloak)
    static final String GERANT = "11111111-1111-1111-1111-111111111111";
    static final String CHAUFFEUR = "22222222-2222-2222-2222-222222222222";
    static final String CHAUFFEUR_ID = "33333333-3333-3333-3333-333333333333";
    static final String VEHICULE_ID = "44444444-4444-4444-4444-444444444444";

    @Autowired
    MockMvc mvc;

    /** MinIO n'est pas démarré pendant les tests : les fichiers ne sont pas réellement écrits. */
    @MockitoBean
    StockagePhotos stockage;

    static RequestPostProcessor gerant() {
        return jwt().jwt(j -> j.subject(GERANT)).authorities(new SimpleGrantedAuthority("ROLE_GERANT"));
    }

    static RequestPostProcessor chauffeur() {
        return jwt().jwt(j -> j.subject(CHAUFFEUR)).authorities(new SimpleGrantedAuthority("ROLE_CHAUFFEUR"));
    }

    @Test
    void uneCommandeEstPlanifieePuisLivree() throws Exception {
        String aujourdHui = LocalDate.now(ZoneId.of("Europe/Paris")).toString();

        // 1. Le gérant saisit une commande
        String commande = """
            {"clientNom": "Restaurant Le Midi", "adresse": "12 rue de la Paix, 75002 Paris",
             "dateLivraison": "%s", "debutCreneau": "08:00", "finCreneau": "10:00",
             "notes": "Livrer par l'entrée de service"}
            """.formatted(aujourdHui);
        String reponseCommande = mvc.perform(post("/api/commandes").with(gerant())
                .contentType(MediaType.APPLICATION_JSON).content(commande))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.statut").value("A_PLANIFIER"))
            .andReturn().getResponse().getContentAsString();
        String commandeId = JsonPath.read(reponseCommande, "$.id");

        // 2. Il crée la tournée du jour pour le chauffeur
        String tournee = """
            {"date": "%s", "chauffeurId": "%s", "vehiculeId": "%s", "commandeIds": ["%s"]}
            """.formatted(aujourdHui, CHAUFFEUR_ID, VEHICULE_ID, commandeId);
        String reponseTournee = mvc.perform(post("/api/tournees").with(gerant())
                .contentType(MediaType.APPLICATION_JSON).content(tournee))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.arrets[0].statut").value("PLANIFIE"))
            .andReturn().getResponse().getContentAsString();
        String arretId = JsonPath.read(reponseTournee, "$.arrets[0].id");
        String tourneeId = JsonPath.read(reponseTournee, "$.id");

        // Elle apparaît dans la liste des tournées du jour du back-office
        mvc.perform(get("/api/tournees").param("date", aujourdHui).with(gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.id == '%s')].progression".formatted(tourneeId)).value("0/1"));

        // 3. Le chauffeur voit sa tournée
        mvc.perform(get("/api/chauffeurs/moi/tournee-du-jour").with(chauffeur()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.arrets[0].clientNom").value("Restaurant Le Midi"));

        // 4. Il envoie la signature (image), puis valide la livraison avec la clé reçue
        String reponseSignature = mvc.perform(multipart("/api/arrets/{id}/photo", arretId)
                .file(new MockMultipartFile("fichier", "signature.png", "image/png", new byte[] {1, 2, 3}))
                .with(chauffeur()))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        String signatureCle = JsonPath.read(reponseSignature, "$.cle");
        String preuve = """
            {"signatureCle": "%s", "nomReceptionnaire": "Paul"}
            """.formatted(signatureCle);
        mvc.perform(post("/api/arrets/{id}/livrer", arretId).with(chauffeur())
                .contentType(MediaType.APPLICATION_JSON).content(preuve))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statut").value("LIVRE"));

        // 5. Un envoi rejoué (app hors ligne) ne crée pas d'erreur
        mvc.perform(post("/api/arrets/{id}/livrer", arretId).with(chauffeur())
                .contentType(MediaType.APPLICATION_JSON).content(preuve))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statut").value("LIVRE"));
    }

    @Test
    void uneLivraisonSansPreuveEstRefusee() throws Exception {
        mvc.perform(post("/api/arrets/{id}/livrer", "55555555-5555-5555-5555-555555555555").with(chauffeur())
                .contentType(MediaType.APPLICATION_JSON).content("{\"nomReceptionnaire\": \"Paul\"}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void unChauffeurNePeutPasCreerDeCommande() throws Exception {
        // Corps valide : sinon la validation répondrait 400 avant le contrôle des rôles
        String commande = """
            {"clientNom": "Test", "adresse": "1 rue Test", "dateLivraison": "2030-01-01"}
            """;
        mvc.perform(post("/api/commandes").with(chauffeur())
                .contentType(MediaType.APPLICATION_JSON).content(commande))
            .andExpect(status().isForbidden());
    }

    @Test
    void sansJetonLAccesEstRefuse() throws Exception {
        mvc.perform(get("/api/chauffeurs/moi/tournee-du-jour"))
            .andExpect(status().isUnauthorized());
    }
}
