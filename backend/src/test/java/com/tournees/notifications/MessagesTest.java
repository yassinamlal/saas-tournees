package com.tournees.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

/** Textes des e-mails : sans Spring ni Docker. */
class MessagesTest {

    @Test
    void annonceLeJourLHeureEtLeCreneau() {
        var email = Messages.livraisonPrevue("cafe@test.fr", "Primeurs Démo", "Café des Terreaux",
            "5 place des Terreaux, Lyon", LocalDate.of(2026, 12, 14), Instant.parse("2026-12-14T09:30:00Z"),
            LocalTime.of(10, 0), LocalTime.of(11, 0), "http://localhost:4200/ma-livraison/abc");

        assertThat(email.sujet()).isEqualTo("Livraison prévue lundi 14 décembre vers 10:30 – Primeurs Démo");
        assertThat(email.nomExpediteur()).isEqualTo("Primeurs Démo");
        assertThat(email.texte())
            .contains("Bonjour Café des Terreaux,")
            .contains("Primeurs Démo vous livrera lundi 14 décembre vers 10:30.")
            .contains("Créneau demandé : 10:00 – 11:00.")
            .contains("Suivre ma livraison en direct : http://localhost:4200/ma-livraison/abc");
        assertThat(email.html()).contains("href=\"http://localhost:4200/ma-livraison/abc\"");
    }

    @Test
    void leHtmlEchappeLesDonneesDuClient() {
        var email = Messages.livree("x@test.fr", "Primeurs", "<script>alert(1)</script>", "1 rue A",
            Instant.parse("2026-12-14T09:42:00Z"), "Paul & Jo", null);

        assertThat(email.html()).doesNotContain("<script>").contains("&lt;script&gt;").contains("Paul &amp; Jo");
        assertThat(email.texte()).contains("livrée lundi 14 décembre à 10:42").contains("Reçue par : Paul & Jo.")
            .doesNotContain("photo");
    }

    @Test
    void seulsLesEchecsQuiDemandentUneActionSontAnnonces() {
        var instant = Instant.parse("2026-12-14T09:05:00Z");
        assertThat(Messages.echec("x@test.fr", "P", "C", "1 rue A", "CLIENT_ABSENT", instant).texte())
            .contains("n'a trouvé personne").contains("P va vous recontacter");
        assertThat(Messages.echec("x@test.fr", "P", "C", "1 rue A", "ADRESSE_INTROUVABLE", instant).texte())
            .contains("n'a pas trouvé l'adresse : 1 rue A.");
        assertThat(Messages.echec("x@test.fr", "P", "C", "1 rue A", "REFUS", instant)).isNull();
        assertThat(Messages.echec("x@test.fr", "P", "C", "1 rue A", "AUTRE", instant)).isNull();
    }
}
