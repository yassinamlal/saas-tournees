package com.tournees.commandes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import com.anthropic.core.ObjectMappers;
import com.fasterxml.jackson.databind.JsonNode;

import org.junit.jupiter.api.Test;

/**
 * Vérifie la requête envoyée à Claude, sans appel réseau ni clé d'API.
 * La construction valide aussi le schéma JSON dérivé de {@link ExtractionIa}.
 */
class ClaudeExtracteurCommandesTest {

    static final LocalDate AUJOURDHUI = LocalDate.of(2026, 12, 12);

    final ClaudeExtracteurCommandes extracteur = new ClaudeExtracteurCommandes("claude-opus-5-5", "medium", "");

    JsonNode corps(DocumentAAnalyser document) {
        var params = extracteur.parametres(document, AUJOURDHUI);
        return ObjectMappers.jsonMapper().valueToTree(params.rawParams()._body());
    }

    @Test
    void unTexteEstEnvoyeAvecLaDateDuJourEtLeSchema() {
        JsonNode corps = corps(new DocumentAAnalyser("Livrez 3 cartons demain chez Dupont", null, null));

        assertThat(corps.at("/model").asText()).isEqualTo("claude-opus-5-5");
        assertThat(corps.at("/output_config/effort").asText()).isEqualTo("medium");
        assertThat(corps.at("/output_config/format/type").asText()).isEqualTo("json_schema");
        assertThat(corps.at("/output_config/format/schema/properties/commandes").isMissingNode()).isFalse();
        assertThat(corps.at("/fallbacks").asText()).isEqualTo("default");
        assertThat(corps.at("/system").asText()).contains("N'invente jamais une adresse");

        JsonNode contenu = corps.at("/messages/0/content");
        assertThat(contenu).hasSize(1);
        assertThat(contenu.get(0).get("text").asText())
            .contains("samedi 12 décembre 2026 (2026-12-12)")
            .contains("<document>\nLivrez 3 cartons demain chez Dupont\n</document>");
    }

    @Test
    void unPdfPasseAvantLaConsigne() {
        JsonNode contenu = corps(new DocumentAAnalyser(null, new byte[] {1, 2, 3}, "application/pdf"))
            .at("/messages/0/content");

        assertThat(contenu).hasSize(2);
        assertThat(contenu.get(0).at("/type").asText()).isEqualTo("document");
        assertThat(contenu.get(0).at("/source/media_type").asText()).isEqualTo("application/pdf");
        assertThat(contenu.get(0).at("/source/data").asText()).isEqualTo("AQID");
        assertThat(contenu.get(1).get("text").asText()).endsWith("de ce fichier.");
    }

    @Test
    void unePhotoEstEnvoyeeCommeImage() {
        JsonNode contenu = corps(new DocumentAAnalyser("voir photo", new byte[] {1}, "image/jpeg"))
            .at("/messages/0/content");

        assertThat(contenu.get(0).at("/type").asText()).isEqualTo("image");
        assertThat(contenu.get(0).at("/source/media_type").asText()).isEqualTo("image/jpeg");
        assertThat(contenu.get(1).get("text").asText()).endsWith("de ce fichier et de ce texte.");
    }

    @Test
    void unTypeInconnuEstRefuse() {
        assertThatThrownBy(() -> extracteur.parametres(
            new DocumentAAnalyser(null, new byte[] {1}, "application/zip"), AUJOURDHUI))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void lErreurDeLApiEstExpliqueeAuGerant() {
        var credit = com.anthropic.errors.BadRequestException.builder()
            .headers(com.anthropic.core.http.Headers.builder().build())
            .body(com.anthropic.core.JsonValue.from(java.util.Map.of("type", "error", "error", java.util.Map.of(
                "type", "invalid_request_error",
                "message", "Your credit balance is too low to access the Anthropic API."))))
            .build();
        String raison = ClaudeExtracteurCommandes.raisonApi(credit);
        org.assertj.core.api.Assertions.assertThat(raison).isEqualTo("Your credit balance is too low to access the Anthropic API.");
        org.assertj.core.api.Assertions.assertThat(ClaudeExtracteurCommandes.traduire(400, raison, credit).getMessage())
            .startsWith("Crédit de l'API Claude épuisé");

        org.assertj.core.api.Assertions.assertThat(ClaudeExtracteurCommandes.traduire(400, "model: unknown", null).getMessage())
            .isEqualTo("Requête refusée par l'API Claude : model: unknown");
        org.assertj.core.api.Assertions.assertThat(ClaudeExtracteurCommandes.traduire(413, "Request too large", null).getMessage())
            .startsWith("Document trop volumineux");
    }
}
