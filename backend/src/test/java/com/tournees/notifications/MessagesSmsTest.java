package com.tournees.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class MessagesSmsTest {

    static final Instant H = Instant.parse("2026-12-16T09:42:00Z");

    @Test
    void annonceLaLivraisonAvecLeLienDeSuivi() {
        var sms = MessagesSms.livraisonPrevue("+33612345678", "Primeurs Démo", LocalDate.of(2026, 12, 16), H,
            "https://suivi.test/ma-livraison/abc");
        assertThat(sms.destinataire()).isEqualTo("+33612345678");
        assertThat(sms.texte()).isEqualTo(
            "Primeurs Démo : livraison prévue mer. 16/12 vers 10:42. Suivi : https://suivi.test/ma-livraison/abc");
    }

    @Test
    void textesCourtsPourLaLivraisonEtLesEchecs() {
        assertThat(MessagesSms.livree("+33612345678", "Primeurs Démo", H, "Léa").texte())
            .isEqualTo("Primeurs Démo : votre commande a été livrée à 10:42 (reçue par Léa).");
        assertThat(MessagesSms.livree("+33612345678", "Primeurs Démo", H, null).texte())
            .isEqualTo("Primeurs Démo : votre commande a été livrée à 10:42.");
        assertThat(MessagesSms.echec("+33612345678", "Primeurs Démo", "CLIENT_ABSENT", H).texte())
            .contains("n'a trouvé personne").hasSizeLessThan(140);
        assertThat(MessagesSms.echec("+33612345678", "P", "REFUS", H)).isNull();
    }
}
