package com.tournees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.jayway.jsonpath.JsonPath;
import com.tournees.commandes.Geocodeur;
import com.tournees.commandes.Geocodeur.Position;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Optimisation de bout en bout : géocodage (doublure), trajets estimés (OSRM volontairement
 * injoignable), Timefold, puis création de la tournée proposée. Nécessite Docker (Testcontainers).
 */
@SpringBootTest(properties = {
    "tournees.osrm.url=http://localhost:1",
    "tournees.optimisation.duree-max=3s",
    "tournees.optimisation.sans-amelioration=500ms"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OptimisationTest {

    static final String DATE = "2033-01-10";

    /** Positions dans Lyon, autour du dépôt de démo (place Bellecour). */
    static final Map<String, Position> POSITIONS = Map.of(
        "1 quai Saint-Antoine, Lyon", new Position(45.7640, 4.8300),
        "20 cours Charlemagne, Lyon", new Position(45.7440, 4.8180),
        "5 place des Terreaux, Lyon", new Position(45.7676, 4.8344),
        "50 rue Garibaldi, Lyon", new Position(45.7600, 4.8520));

    @Autowired
    MockMvc mvc;

    @MockitoBean
    Geocodeur geocodeur;

    @BeforeEach
    void geocodage() {
        when(geocodeur.localiser(anyString())).thenAnswer(i -> Optional.ofNullable(POSITIONS.get(i.<String>getArgument(0))));
    }

    void commande(String client, String adresse, String debut, String fin) throws Exception {
        String corps = """
            {"clientNom": "%s", "adresse": "%s", "dateLivraison": "%s", "debutCreneau": %s, "finCreneau": %s}
            """.formatted(client, adresse, DATE, debut == null ? "null" : "\"" + debut + "\"",
            fin == null ? "null" : "\"" + fin + "\"");
        mvc.perform(post("/api/commandes").with(ImportCsvTest.gerant())
                .contentType(MediaType.APPLICATION_JSON).content(corps))
            .andExpect(status().isCreated());
    }

    @Test
    void proposeUneTourneeQuiRespecteLesCreneauxPuisLaCree() throws Exception {
        commande("Opti Saint-Antoine", "1 quai Saint-Antoine, Lyon", null, null);
        commande("Opti Charlemagne", "20 cours Charlemagne, Lyon", null, "07:30");
        commande("Opti Terreaux", "5 place des Terreaux, Lyon", "10:00", "11:00");
        commande("Opti Garibaldi", "50 rue Garibaldi, Lyon", null, null);
        commande("Opti Introuvable", "Lieu-dit qui n'existe pas", null, null);

        String reponse = mvc.perform(post("/api/optimisation").param("date", DATE).with(ImportCsvTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.realisable").value(true))
            .andExpect(jsonPath("$.trajetsEstimes").value(true))
            .andExpect(jsonPath("$.tournees.length()").value(1))
            .andExpect(jsonPath("$.tournees[0].chauffeurNom").value("Karim Démo"))
            // Un véhicule libre ce jour-là est proposé avec la tournée
            .andExpect(jsonPath("$.tournees[0].vehiculeId").isNotEmpty())
            .andExpect(jsonPath("$.tournees[0].immatriculation").isNotEmpty())
            .andExpect(jsonPath("$.tournees[0].depart").value("07:00:00"))
            .andExpect(jsonPath("$.tournees[0].arrets.length()").value(4))
            .andExpect(jsonPath("$.nonPlanifiees.length()").value(1))
            .andExpect(jsonPath("$.nonPlanifiees[0].clientNom").value("Opti Introuvable"))
            .andReturn().getResponse().getContentAsString();

        // Charlemagne (avant 7 h 30) en premier ; Terreaux (créneau 10 h - 11 h) livré à l'ouverture du créneau
        List<String> ordre = JsonPath.read(reponse, "$.tournees[0].arrets[*].clientNom");
        assertThat(ordre.get(0)).isEqualTo("Opti Charlemagne");
        List<String> heures = JsonPath.read(reponse, "$.tournees[0].arrets[*].heurePrevue");
        int terreaux = ordre.indexOf("Opti Terreaux");
        assertThat(heures.get(terreaux)).isEqualTo("10:00:00");
        List<Integer> retards = JsonPath.read(reponse, "$.tournees[0].arrets[*].retardMinutes");
        assertThat(retards).containsOnly(0);

        // Le gérant valide : le back-office crée la tournée avec l'ordre et les heures proposés
        List<String> commandeIds = JsonPath.read(reponse, "$.tournees[0].arrets[*].commandeId");
        String chauffeurId = JsonPath.read(reponse, "$.tournees[0].chauffeurId");
        String tournee = """
            {"date": "%s", "chauffeurId": "%s", "commandeIds": ["%s"], "heuresPrevues": ["%s"]}
            """.formatted(DATE, chauffeurId, String.join("\",\"", commandeIds),
            String.join("\",\"", heures.stream().map(h -> h.substring(0, 5)).toList()));
        mvc.perform(post("/api/tournees").with(ImportCsvTest.gerant())
                .contentType(MediaType.APPLICATION_JSON).content(tournee))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.arrets[0].clientNom").value("Opti Charlemagne"))
            // 10:00 à Paris le 10 janvier = 09:00 UTC
            .andExpect(jsonPath("$.arrets[%d].eta".formatted(terreaux)).value("2033-01-10T09:00:00Z"));

        // Le chauffeur a maintenant une tournée : il n'est plus proposé, et il ne reste que la commande introuvable
        mvc.perform(post("/api/optimisation").param("date", DATE).with(ImportCsvTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tournees").isEmpty())
            .andExpect(jsonPath("$.nonPlanifiees.length()").value(1));

        // Une nouvelle commande ce jour-là, mais plus aucun chauffeur libre : 409 avec une explication
        commande("Opti Tardive", "50 rue Garibaldi, Lyon", null, null);
        mvc.perform(post("/api/optimisation").param("date", DATE).with(ImportCsvTest.gerant()))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("tous ont déjà une tournée")));
    }

    @Test
    void uneDateSansCommandeRenvoieUnePropositionVide() throws Exception {
        mvc.perform(post("/api/optimisation").param("date", "2033-02-01").with(ImportCsvTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tournees").isEmpty())
            .andExpect(jsonPath("$.nonPlanifiees").isEmpty());
    }

    @Test
    void unChauffeurNePeutPasOptimiser() throws Exception {
        mvc.perform(post("/api/optimisation").param("date", DATE).with(ImportCsvTest.chauffeur()))
            .andExpect(status().isForbidden());
    }

    @Test
    void lesHeuresPrevuesDoiventCorrespondreAuxCommandes() throws Exception {
        mvc.perform(post("/api/tournees").with(ImportCsvTest.gerant()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"date": "2033-03-01", "chauffeurId": "33333333-3333-3333-3333-333333333333",
                     "commandeIds": ["55555555-5555-5555-5555-555555555555"], "heuresPrevues": []}
                    """))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/tournees").param("date", "2033-03-01").with(ImportCsvTest.gerant()))
            .andExpect(jsonPath("$").isEmpty());
    }
}
