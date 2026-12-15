package com.tournees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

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

/**
 * Ce que l'app chauffeur envoie en plus des statuts : photo de preuve (MinIO, doublure ici)
 * et positions GPS. Nécessite Docker (Testcontainers).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AppChauffeurTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    StockagePhotos stockage;

    static MockMultipartFile photo(String type) {
        return new MockMultipartFile("fichier", "livraison.jpg", type, new byte[] {(byte) 0xFF, (byte) 0xD8, 1, 2});
    }

    /** Crée une commande et la tournée du jour du chauffeur de démo ; renvoie l'id de l'arrêt. */
    String arretDuJour(String client) throws Exception {
        String aujourdHui = LocalDate.now(ZoneId.of("Europe/Paris")).toString();
        String commande = mvc.perform(post("/api/commandes").with(TourneeFlowTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"clientNom": "%s", "adresse": "5 place des Terreaux, Lyon", "dateLivraison": "%s"}
                    """.formatted(client, aujourdHui)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String tournee = mvc.perform(post("/api/tournees").with(TourneeFlowTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"date": "%s", "chauffeurId": "%s", "commandeIds": ["%s"]}
                    """.formatted(aujourdHui, TourneeFlowTest.CHAUFFEUR_ID, JsonPath.read(commande, "$.id"))))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(tournee, "$.arrets[0].id");
    }

    @Test
    void laPhotoEstStockeeEtSertDePreuveDeLivraison() throws Exception {
        String arretId = arretDuJour("App Photo");

        String reponse = mvc.perform(multipart("/api/arrets/{id}/photo", arretId).file(photo("image/jpeg"))
                .with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        String cle = JsonPath.read(reponse, "$.cle");
        assertThat(cle).contains("/" + arretId + "/").endsWith(".jpg");
        verify(stockage).enregistrer(eq(cle), eq("image/jpeg"), eq(4L), any(InputStream.class));

        mvc.perform(post("/api/arrets/{id}/livrer", arretId).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"photoCle": "%s", "latitude": 45.7676, "longitude": 4.8344}
                    """.formatted(cle)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statut").value("LIVRE"));
    }

    @Test
    void uneLivraisonNePeutPasCiterLaPhotoDUnAutreArret() throws Exception {
        String arretId = arretDuJour("App Autre photo");
        mvc.perform(post("/api/arrets/{id}/livrer", arretId).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"photoCle\": \"00000000-0000-0000-0000-000000000001/autre-arret/x.jpg\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("Ce fichier n'appartient pas à cette livraison"));
    }

    @Test
    void seulesLesImagesSontAcceptees() throws Exception {
        String arretId = arretDuJour("App PDF");
        mvc.perform(multipart("/api/arrets/{id}/photo", arretId).file(photo("application/pdf"))
                .with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isUnsupportedMediaType());
        verify(stockage, org.mockito.Mockito.never()).enregistrer(any(), any(), anyLong(), any());
    }

    @Test
    void unChauffeurNePeutPasEnvoyerDePhotoPourLArretDUnAutre() throws Exception {
        mvc.perform(multipart("/api/arrets/{id}/photo", "55555555-5555-5555-5555-555555555555")
                .file(photo("image/jpeg")).with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isNotFound());
    }

    @Test
    void lesPositionsSontEnregistreesEtLeGerantVoitLaDerniere() throws Exception {
        Instant maintenant = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        mvc.perform(post("/api/chauffeurs/moi/positions").with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"positions": [
                      {"latitude": 45.7578, "longitude": 4.8320, "precisionMetres": 12.0, "horodatage": "%s"},
                      {"latitude": 45.7676, "longitude": 4.8344, "precisionMetres": 8.5, "horodatage": "%s"}
                    ]}
                    """.formatted(maintenant.minusSeconds(30), maintenant)))
            .andExpect(status().isNoContent());

        mvc.perform(get("/api/chauffeurs/positions").with(TourneeFlowTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.chauffeurId == '%s')].latitude".formatted(TourneeFlowTest.CHAUFFEUR_ID))
                .value(45.7676))
            .andExpect(jsonPath("$[?(@.chauffeurId == '%s')].horodatage".formatted(TourneeFlowTest.CHAUFFEUR_ID))
                .value(maintenant.toString()));
    }

    @Test
    void unePositionInvalideOuUnLotTropGrosEstRefuse() throws Exception {
        mvc.perform(post("/api/chauffeurs/moi/positions").with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"positions\": [{\"latitude\": 120, \"longitude\": 4.8, \"horodatage\": \"2030-01-01T08:00:00Z\"}]}"))
            .andExpect(status().isBadRequest());

        String lot = IntStream.range(0, 501)
            .mapToObj(i -> "{\"latitude\": 45.7, \"longitude\": 4.8, \"horodatage\": \"2030-01-01T08:00:00Z\"}")
            .collect(Collectors.joining(",", "{\"positions\": [", "]}"));
        mvc.perform(post("/api/chauffeurs/moi/positions").with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON).content(lot))
            .andExpect(status().isBadRequest());
    }

    @Test
    void leChauffeurNeVoitPasLesPositionsDesAutres() throws Exception {
        mvc.perform(get("/api/chauffeurs/positions").with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isForbidden());
    }

    @Test
    void laCarteDeSuiviMontreLeDepotLesArretsPlacesEtLaPositionDuChauffeur() throws Exception {
        String date = "2021-03-04";
        String commande = mvc.perform(post("/api/commandes").with(TourneeFlowTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"clientNom": "Suivi Terreaux", "adresse": "5 place des Terreaux, Lyon",
                     "latitude": 45.7676, "longitude": 4.8344, "dateLivraison": "%s"}
                    """.formatted(date)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/tournees").with(TourneeFlowTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"date": "%s", "chauffeurId": "%s", "commandeIds": ["%s"]}
                    """.formatted(date, TourneeFlowTest.CHAUFFEUR_ID, JsonPath.read(commande, "$.id"))))
            .andExpect(status().isCreated());
        mvc.perform(post("/api/chauffeurs/moi/positions").with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"positions": [
                      {"latitude": 45.7590, "longitude": 4.8320, "horodatage": "2021-03-03T17:00:00Z"},
                      {"latitude": 45.7600, "longitude": 4.8330, "horodatage": "2021-03-04T08:00:00Z"},
                      {"latitude": 37.4220, "longitude": -122.0841, "horodatage": "2021-03-04T23:30:00Z"}
                    ]}
                    """))
            .andExpect(status().isNoContent());

        mvc.perform(get("/api/suivi").param("date", date).with(TourneeFlowTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.date").value(date))
            .andExpect(jsonPath("$.depot.latitude").value(45.7578))
            .andExpect(jsonPath("$.tournees.length()").value(1))
            .andExpect(jsonPath("$.tournees[0].chauffeurNom").value("Karim Démo"))
            .andExpect(jsonPath("$.tournees[0].progression").value("0/1"))
            // la dernière position du 4 mars à Paris (la suivante est déjà le 5 mars à 00:30)
            .andExpect(jsonPath("$.tournees[0].position.latitude").value(45.76))
            .andExpect(jsonPath("$.tournees[0].arrets[0].clientNom").value("Suivi Terreaux"))
            .andExpect(jsonPath("$.tournees[0].arrets[0].latitude").value(45.7676))
            .andExpect(jsonPath("$.tournees[0].arrets[0].statut").value("PLANIFIE"));

        mvc.perform(get("/api/suivi").param("date", "2021-03-05").with(TourneeFlowTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tournees.length()").value(0));
    }

    @Test
    void leChauffeurNAPasAccesALaCarteDeSuivi() throws Exception {
        mvc.perform(get("/api/suivi").with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isForbidden());
    }

    @Test
    void leGerantVoitLaPreuveDeLivraisonEtSaPhoto() throws Exception {
        String arretId = arretDuJour("Preuve Gérant");
        String cle = JsonPath.read(mvc.perform(multipart("/api/arrets/{id}/photo", arretId).file(photo("image/jpeg"))
                .with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.cle");
        mvc.perform(post("/api/arrets/{id}/livrer", arretId).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"photoCle": "%s", "nomReceptionnaire": "Paul", "commentaire": "Laissé à l'accueil",
                     "latitude": 45.7677, "longitude": 4.8345, "horodatage": "2026-12-15T09:42:00Z"}
                    """.formatted(cle)))
            .andExpect(status().isOk());

        mvc.perform(get("/api/arrets/{id}", arretId).with(TourneeFlowTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.clientNom").value("Preuve Gérant"))
            .andExpect(jsonPath("$.statut").value("LIVRE"))
            .andExpect(jsonPath("$.livraison.nomReceptionnaire").value("Paul"))
            .andExpect(jsonPath("$.livraison.commentaire").value("Laissé à l'accueil"))
            .andExpect(jsonPath("$.livraison.latitude").value(45.7677))
            .andExpect(jsonPath("$.livraison.horodatage").value("2026-12-15T09:42:00Z"))
            .andExpect(jsonPath("$.livraison.photo").value(true))
            .andExpect(jsonPath("$.livraison.signature").value(false))
            .andExpect(jsonPath("$.incident").doesNotExist());

        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, 9, 9};
        org.mockito.Mockito.when(stockage.lire(cle))
            .thenReturn(new StockagePhotos.FichierStocke("image/jpeg", jpeg.length, new java.io.ByteArrayInputStream(jpeg)));
        mvc.perform(get("/api/arrets/{id}/photo", arretId).with(TourneeFlowTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType("image/jpeg"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().bytes(jpeg));

        mvc.perform(get("/api/arrets/{id}/signature", arretId).with(TourneeFlowTest.gerant()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Pas de signature pour cette livraison"));
    }

    @Test
    void leGerantVoitLIncidentSignale() throws Exception {
        String arretId = arretDuJour("Preuve Incident");
        mvc.perform(post("/api/arrets/{id}/incident", arretId).with(TourneeFlowTest.chauffeur())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\": \"CLIENT_ABSENT\", \"commentaire\": \"Personne, avis laissé\"}"))
            .andExpect(status().isOk());

        mvc.perform(get("/api/arrets/{id}", arretId).with(TourneeFlowTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statut").value("ECHEC"))
            .andExpect(jsonPath("$.incident.type").value("CLIENT_ABSENT"))
            .andExpect(jsonPath("$.incident.commentaire").value("Personne, avis laissé"))
            .andExpect(jsonPath("$.livraison").doesNotExist());
        mvc.perform(get("/api/arrets/{id}/photo", arretId).with(TourneeFlowTest.gerant()))
            .andExpect(status().isNotFound());
    }

    @Test
    void lesPreuvesSontReserveesAuGerantDeLEntreprise() throws Exception {
        String arretId = arretDuJour("Preuve Accès");
        mvc.perform(get("/api/arrets/{id}", arretId).with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/arrets/{id}/photo", arretId).with(TourneeFlowTest.chauffeur()))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/arrets/{id}", "55555555-5555-5555-5555-555555555555").with(TourneeFlowTest.gerant()))
            .andExpect(status().isNotFound());
    }
}
