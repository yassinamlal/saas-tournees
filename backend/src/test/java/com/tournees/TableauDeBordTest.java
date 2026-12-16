package com.tournees;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tournees.tournees.StockagePhotos;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Tableau de bord du gérant, sur une date que seul ce test utilise. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TableauDeBordTest {

    static final String JOUR = "2033-03-07";

    @Autowired
    MockMvc mvc;

    /** Pas de MinIO pendant les tests : l'envoi des preuves passe par une doublure. */
    @MockitoBean
    StockagePhotos stockage;

    String commande(String nom) throws Exception {
        return JsonPath.read(mvc.perform(post("/api/commandes").with(TourneeFlowTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"clientNom": "%s", "adresse": "1 quai Saint-Antoine, Lyon", "dateLivraison": "%s"}
                    """.formatted(nom, JOUR)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    @Test
    void leGerantVoitLesIndicateursDeLaPeriode() throws Exception {
        String a = commande("Bord A");
        String b = commande("Bord B");
        String c = commande("Bord C");
        String tournee = mvc.perform(post("/api/tournees").with(TourneeFlowTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"date": "%s", "chauffeurId": "%s", "commandeIds": ["%s", "%s", "%s"]}
                    """.formatted(JOUR, TourneeFlowTest.CHAUFFEUR_ID, a, b, c)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String livre = JsonPath.read(tournee, "$.arrets[0].id");
        String absent = JsonPath.read(tournee, "$.arrets[1].id");

        String cle = JsonPath.read(mvc.perform(multipart("/api/arrets/{id}/photo", livre)
                .file(new MockMultipartFile("fichier", "s.png", "image/png", new byte[] {1, 2, 3}))
                .with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.cle");
        mvc.perform(post("/api/arrets/{id}/livrer", livre).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON).content("{\"signatureCle\": \"%s\"}".formatted(cle)))
            .andExpect(status().isOk());
        mvc.perform(post("/api/arrets/{id}/incident", absent).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON).content("{\"type\": \"CLIENT_ABSENT\"}"))
            .andExpect(status().isOk());

        mvc.perform(get("/api/tableau-de-bord").param("du", "2033-03-06").param("au", JOUR)
                .with(TourneeFlowTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totaux.tournees").value(1))
            .andExpect(jsonPath("$.totaux.arrets").value(3))
            .andExpect(jsonPath("$.totaux.livrees").value(1))
            .andExpect(jsonPath("$.totaux.nonLivrees").value(1))
            .andExpect(jsonPath("$.totaux.enAttente").value(1))
            .andExpect(jsonPath("$.totaux.tauxReussite").value(50.0))
            .andExpect(jsonPath("$.parJour.length()").value(2))
            .andExpect(jsonPath("$.parJour[1].livrees").value(1))
            .andExpect(jsonPath("$.echecsParMotif[0].motif").value("CLIENT_ABSENT"))
            .andExpect(jsonPath("$.parChauffeur[0].chauffeurId").value(TourneeFlowTest.CHAUFFEUR_ID))
            .andExpect(jsonPath("$.parChauffeur[0].nom").isNotEmpty());
    }

    @Test
    void periodeInvalideEtAccesReserveAuGerant() throws Exception {
        mvc.perform(get("/api/tableau-de-bord").param("du", "2033-03-07").param("au", "2033-03-01")
                .with(TourneeFlowTest.gerant()))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/tableau-de-bord").param("du", "2033-01-01").param("au", "2033-12-31")
                .with(TourneeFlowTest.gerant()))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/tableau-de-bord").param("du", "2033-03-01").param("au", "2033-03-07")
                .with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isForbidden());
    }
}
