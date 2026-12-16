package com.tournees;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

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

/** Lien de suivi du client : page publique, sans compte. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SuiviClientTest {

    @Autowired
    MockMvc mvc;

    /** Pas de MinIO pendant les tests : l'envoi des preuves passe par une doublure. */
    @MockitoBean
    StockagePhotos stockage;

    /** Tournée du jour à deux arrêts ; renvoie les jetons de suivi et les identifiants des arrêts. */
    List<String[]> tourneeDeDeuxArrets() throws Exception {
        String aujourdHui = LocalDate.now(ZoneId.of("Europe/Paris")).toString();
        String[] commandes = new String[2];
        for (int i = 0; i < 2; i++) {
            String reponse = mvc.perform(post("/api/commandes").with(TourneeFlowTest.gerant())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"clientNom": "Suivi %d", "adresse": "%d rue Mercière, Lyon", "dateLivraison": "%s",
                         "debutCreneau": "08:00", "finCreneau": "12:00"}
                        """.formatted(i, i + 1, aujourdHui)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            commandes[i] = JsonPath.read(reponse, "$.id");
        }
        String tournee = mvc.perform(post("/api/tournees").with(TourneeFlowTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"date": "%s", "chauffeurId": "%s", "commandeIds": ["%s", "%s"]}
                    """.formatted(aujourdHui, TourneeFlowTest.CHAUFFEUR_ID, commandes[0], commandes[1])))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return List.of(
            new String[] {JsonPath.read(tournee, "$.arrets[0].jetonSuivi"), JsonPath.read(tournee, "$.arrets[0].id")},
            new String[] {JsonPath.read(tournee, "$.arrets[1].jetonSuivi"), JsonPath.read(tournee, "$.arrets[1].id")});
    }

    @Test
    void leClientSuitSaLivraisonSansCompte() throws Exception {
        var arrets = tourneeDeDeuxArrets();
        String premier = arrets.get(0)[0];
        String second = arrets.get(1)[0];

        mvc.perform(get("/api/public/suivi/{jeton}", second))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", containsString("no-store")))
            .andExpect(jsonPath("$.entreprise").value("Primeurs Démo"))
            .andExpect(jsonPath("$.clientNom").value("Suivi 1"))
            .andExpect(jsonPath("$.etat").value("PREVUE"))
            .andExpect(jsonPath("$.arretsAvant").value(1))
            .andExpect(jsonPath("$.debutCreneau").value("08:00:00"))
            // Rien sur le chauffeur ni sur les autres clients
            .andExpect(content().string(not(containsString(TourneeFlowTest.CHAUFFEUR_ID))))
            .andExpect(content().string(not(containsString("Suivi 0"))));

        String cle = JsonPath.read(mvc.perform(multipart("/api/arrets/{id}/photo", arrets.get(0)[1])
                .file(new MockMultipartFile("fichier", "signature.png", "image/png", new byte[] {1, 2, 3}))
                .with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.cle");
        mvc.perform(post("/api/arrets/{id}/livrer", arrets.get(0)[1]).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"signatureCle\": \"%s\", \"nomReceptionnaire\": \"Léa\"}".formatted(cle)))
            .andExpect(status().isOk());

        mvc.perform(get("/api/public/suivi/{jeton}", second))
            .andExpect(jsonPath("$.etat").value("EN_ROUTE"))
            .andExpect(jsonPath("$.arretsAvant").value(0));
        mvc.perform(get("/api/public/suivi/{jeton}", premier))
            .andExpect(jsonPath("$.etat").value("LIVREE"))
            .andExpect(jsonPath("$.nomReceptionnaire").value("Léa"))
            .andExpect(jsonPath("$.livreeLe").isNotEmpty());
    }

    @Test
    void unIncidentEstMontreAuClient() throws Exception {
        var arrets = tourneeDeDeuxArrets();
        mvc.perform(post("/api/arrets/{id}/incident", arrets.get(0)[1]).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON).content("{\"type\": \"CLIENT_ABSENT\"}"))
            .andExpect(status().isOk());

        mvc.perform(get("/api/public/suivi/{jeton}", arrets.get(0)[0]))
            .andExpect(jsonPath("$.etat").value("NON_LIVREE"))
            .andExpect(jsonPath("$.motifEchec").value("CLIENT_ABSENT"));
    }

    @Test
    void unJetonInconnuDonne404EtLesAutresRoutesRestentProtegees() throws Exception {
        mvc.perform(get("/api/public/suivi/{jeton}", "x".repeat(43))).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/suivi/{jeton}", "court")).andExpect(status().isNotFound());
        mvc.perform(get("/api/tournees")).andExpect(status().isUnauthorized());
    }
}
