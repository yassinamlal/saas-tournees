package com.tournees;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.tournees.commandes.ExtracteurCommandes;
import com.tournees.commandes.ExtractionIa;
import com.tournees.commandes.ExtractionIa.CommandeExtraite;
import com.tournees.commandes.ImportIaException;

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
 * Import IA de bout en bout, avec une doublure à la place de Claude (aucun appel payant).
 * Nécessite Docker (Testcontainers).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ImportIaTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ExtracteurCommandes extracteur;

    static MockMultipartFile texte(String contenu) {
        return new MockMultipartFile("texte", "", "text/plain", contenu.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void lAnalyseProposeDesCommandesSansRienCreer() throws Exception {
        when(extracteur.extraire(any(), any())).thenReturn(new ExtractionIa(List.of(
            new CommandeExtraite("Épicerie Sud", "", "", "4 place Bellecour, 69002 Lyon", "2032-05-10", "08:00", "10:00",
                "6 cagettes de légumes", List.of("Date déduite de « lundi prochain »")),
            new CommandeExtraite("Bar Nord", "", "", "", "2032-05-10", "", "", "", List.of())),
            List.of("La signature de l'e-mail contient un numéro de téléphone")));

        mvc.perform(multipart("/api/commandes/import-ia/analyse")
                .file(texte("Bonjour, livrez lundi prochain…")).with(ImportCsvTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.commandes.length()").value(2))
            .andExpect(jsonPath("$.commandes[0].clientNom").value("Épicerie Sud"))
            .andExpect(jsonPath("$.commandes[0].dateLivraison").value("2032-05-10"))
            .andExpect(jsonPath("$.commandes[0].debutCreneau").value("08:00:00"))
            .andExpect(jsonPath("$.commandes[0].complete").value(true))
            .andExpect(jsonPath("$.commandes[0].alertes[0]").value("Date déduite de « lundi prochain »"))
            .andExpect(jsonPath("$.commandes[1].complete").value(false))
            .andExpect(jsonPath("$.commandes[1].alertes[0]").value("Adresse de livraison manquante"))
            .andExpect(jsonPath("$.remarques[0]").value("La signature de l'e-mail contient un numéro de téléphone"));

        mvc.perform(get("/api/commandes").param("date", "2032-05-10").with(ImportCsvTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void unFichierTexteEstLuCommeDuTexte() throws Exception {
        when(extracteur.extraire(any(), any())).thenReturn(new ExtractionIa(List.of(), List.of()));
        var eml = new MockMultipartFile("fichier", "commande.eml", "message/rfc822",
            "Objet : commande\n\n2 palettes".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/commandes/import-ia/analyse").file(eml).with(ImportCsvTest.gerant()))
            .andExpect(status().isOk());

        verify(extracteur).extraire(
            argThat(d -> d.texte().contains("2 palettes") && d.fichier() == null), any());
    }

    @Test
    void unFormatNonPrisEnChargeEstRefuseSansAppelerLIa() throws Exception {
        var zip = new MockMultipartFile("fichier", "commandes.zip", "application/zip", new byte[] {1, 2});

        mvc.perform(multipart("/api/commandes/import-ia/analyse").file(zip).with(ImportCsvTest.gerant()))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.detail").value(
                "Format non pris en charge : envoie un PDF, une image (JPEG, PNG, GIF, WebP) ou un texte"));
        verify(extracteur, never()).extraire(any(), any());
    }

    @Test
    void uneRequeteVideEstRefusee() throws Exception {
        mvc.perform(multipart("/api/commandes/import-ia/analyse").with(ImportCsvTest.gerant()))
            .andExpect(status().isBadRequest());
        verify(extracteur, never()).extraire(any(), any());
    }

    @Test
    void uneIaIndisponibleRenvoie503() throws Exception {
        when(extracteur.extraire(any(), any()))
            .thenThrow(new ImportIaException(503, "L'IA est indisponible pour le moment, réessaie plus tard"));

        mvc.perform(multipart("/api/commandes/import-ia/analyse").file(texte("commande")).with(ImportCsvTest.gerant()))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.detail").value("L'IA est indisponible pour le moment, réessaie plus tard"));
    }

    @Test
    void laConfirmationCreeLesCommandesRelues() throws Exception {
        String corps = """
            {"commandes": [
              {"clientNom": "IA Alpha", "adresse": "1 rue Alpha", "dateLivraison": "2032-05-11",
               "debutCreneau": "08:00", "finCreneau": "10:00", "notes": "6 cagettes"},
              {"clientNom": "IA Beta", "adresse": "2 rue Beta", "dateLivraison": "2032-05-11"}
            ]}
            """;

        mvc.perform(post("/api/commandes/import-ia/confirmer").with(ImportCsvTest.gerant())
                .contentType(MediaType.APPLICATION_JSON).content(corps))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.importees").value(2));

        mvc.perform(get("/api/commandes").param("date", "2032-05-11").with(ImportCsvTest.gerant()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].source").value("EMAIL_IA"))
            .andExpect(jsonPath("$[0].notes").value("6 cagettes"));
    }

    @Test
    void uneConfirmationAvecUnCreneauIncoherentNeCreeRien() throws Exception {
        String corps = """
            {"commandes": [
              {"clientNom": "IA Gamma", "adresse": "3 rue Gamma", "dateLivraison": "2032-05-12"},
              {"clientNom": "IA Delta", "adresse": "4 rue Delta", "dateLivraison": "2032-05-12",
               "debutCreneau": "12:00", "finCreneau": "09:00"}
            ]}
            """;

        mvc.perform(post("/api/commandes/import-ia/confirmer").with(ImportCsvTest.gerant())
                .contentType(MediaType.APPLICATION_JSON).content(corps))
            .andExpect(status().is(422))
            .andExpect(jsonPath("$.erreurs[0].ligne").value(2));

        mvc.perform(get("/api/commandes").param("date", "2032-05-12").with(ImportCsvTest.gerant()))
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void uneConfirmationIncompleteEstRefusee() throws Exception {
        mvc.perform(post("/api/commandes/import-ia/confirmer").with(ImportCsvTest.gerant())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"commandes\": [{\"clientNom\": \"IA Epsilon\", \"dateLivraison\": \"2032-05-13\"}]}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void unChauffeurNePeutPasUtiliserLImportIa() throws Exception {
        mvc.perform(multipart("/api/commandes/import-ia/analyse").file(texte("x")).with(ImportCsvTest.chauffeur()))
            .andExpect(status().isForbidden());
        verify(extracteur, never()).extraire(any(), any());
    }
}
