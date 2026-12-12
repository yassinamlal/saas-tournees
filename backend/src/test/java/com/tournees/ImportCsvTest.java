package com.tournees;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Import CSV de bout en bout : envoi du fichier, création en base, rapport d'erreurs.
 * Nécessite Docker (Testcontainers).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ImportCsvTest {

    // Date fixe propre à ce test, pour ne pas croiser les commandes des autres tests
    static final String DATE = "2031-03-14";

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor gerant() {
        return jwt().jwt(j -> j.subject("11111111-1111-1111-1111-111111111111"))
            .authorities(new SimpleGrantedAuthority("ROLE_GERANT"));
    }

    static RequestPostProcessor chauffeur() {
        return jwt().jwt(j -> j.subject("22222222-2222-2222-2222-222222222222"))
            .authorities(new SimpleGrantedAuthority("ROLE_CHAUFFEUR"));
    }

    static MockMultipartFile fichier(String csv) {
        return new MockMultipartFile("fichier", "commandes.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void unFichierValideCreeToutesLesCommandes() throws Exception {
        String csv = """
            Client;Adresse;Date;Début;Fin
            Import Alpha;1 rue Alpha;14/03/2031;08:00;10:00
            Import Beta;2 rue Beta;14/03/2031;09:00;11:00
            Import Alpha;1 rue Alpha;14/03/2031;14:00;16:00
            """;

        mvc.perform(multipart("/api/commandes/import").file(fichier(csv)).with(gerant()))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.lignesLues").value(3))
            .andExpect(jsonPath("$.importees").value(3))
            .andExpect(jsonPath("$.erreurs").isEmpty());

        String liste = mvc.perform(get("/api/commandes").param("date", DATE).with(gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(3))
            .andExpect(jsonPath("$[0].source").value("CSV"))
            .andExpect(jsonPath("$[0].statut").value("A_PLANIFIER"))
            .andReturn().getResponse().getContentAsString();

        // Le client présent deux fois dans le fichier n'est créé qu'une fois
        String clientLigne1 = JsonPath.read(liste, "$[0].clientId");
        String clientLigne3 = JsonPath.read(liste, "$[2].clientId");
        assertThat(clientLigne3).isEqualTo(clientLigne1);
    }

    @Test
    void unFichierAvecUneErreurNeCreeRien() throws Exception {
        String csv = """
            client;adresse;date
            Import Gamma;3 rue Gamma;15/03/2031
            Import Delta;;15/03/2031
            """;

        mvc.perform(multipart("/api/commandes/import").file(fichier(csv)).with(gerant()))
            .andExpect(status().is(422))
            .andExpect(jsonPath("$.importees").value(0))
            .andExpect(jsonPath("$.erreurs[0].ligne").value(3))
            .andExpect(jsonPath("$.erreurs[0].message").value("La colonne « adresse » est vide"));

        mvc.perform(get("/api/commandes").param("date", "2031-03-15").with(gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void unChauffeurNePeutPasImporter() throws Exception {
        mvc.perform(multipart("/api/commandes/import")
                .file(fichier("client;adresse;date\nA;B;14/03/2031\n")).with(chauffeur()))
            .andExpect(status().isForbidden());
    }
}
