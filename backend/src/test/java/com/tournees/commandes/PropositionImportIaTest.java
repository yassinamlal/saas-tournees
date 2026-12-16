package com.tournees.commandes;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.tournees.commandes.ExtractionIa.CommandeExtraite;

import org.junit.jupiter.api.Test;

class PropositionImportIaTest {

    static final LocalDate AUJOURDHUI = LocalDate.of(2026, 12, 12);

    static CommandeExtraite extraite(String client, String adresse, String date, String debut, String fin) {
        return new CommandeExtraite(client, "", "", adresse, date, debut, fin, "", List.of());
    }

    static PropositionImportIa.CommandeProposee convertir(CommandeExtraite brute) {
        return PropositionImportIa.depuis(new ExtractionIa(List.of(brute), List.of()), AUJOURDHUI).commandes().get(0);
    }

    @Test
    void convertitUneCommandeCompleteSansAlerte() {
        var c = convertir(new CommandeExtraite(" Boulangerie Martin ", "", "", "3 rue Neuve, 69001 Lyon", "2026-12-14",
            "08:00", "10:30", "2 caisses de pain", List.of()));

        assertThat(c.complete()).isTrue();
        assertThat(c.alertes()).isEmpty();
        assertThat(c.clientNom()).isEqualTo("Boulangerie Martin");
        assertThat(c.dateLivraison()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(c.debutCreneau()).isEqualTo(LocalTime.of(8, 0));
        assertThat(c.finCreneau()).isEqualTo(LocalTime.of(10, 30));
        assertThat(c.notes()).isEqualTo("2 caisses de pain");
    }

    @Test
    void garderLesAlertesDeLIaEtSignalerLesManques() {
        var c = convertir(new CommandeExtraite("Café du Port", "", "", "", "", "", "", "",
            List.of("Date déduite de « demain »", " ")));

        assertThat(c.complete()).isFalse();
        assertThat(c.alertes()).containsExactly(
            "Date déduite de « demain »", "Adresse de livraison manquante", "Date de livraison manquante");
        assertThat(c.notes()).isNull();
    }

    @Test
    void uneDateIllisibleRendLaCommandeIncomplete() {
        var c = convertir(extraite("A", "1 rue A", "31/02/2026", "", ""));
        assertThat(c.complete()).isFalse();
        assertThat(c.dateLivraison()).isNull();
        assertThat(c.alertes()).containsExactly("Date de livraison illisible : 31/02/2026");
    }

    @Test
    void uneDatePasseeEstSignaleeMaisAcceptee() {
        var c = convertir(extraite("A", "1 rue A", "2026-12-01", "", ""));
        assertThat(c.complete()).isTrue();
        assertThat(c.alertes()).containsExactly("La date de livraison est passée");
    }

    @Test
    void lesHeuresAuFormatFrancaisSontLues() {
        var c = convertir(extraite("A", "1 rue A", "2026-12-14", "8h00", "9:15"));
        assertThat(c.debutCreneau()).isEqualTo(LocalTime.of(8, 0));
        assertThat(c.finCreneau()).isEqualTo(LocalTime.of(9, 15));
    }

    @Test
    void unCreneauIncoherentEstRetireEtSignale() {
        var c = convertir(extraite("A", "1 rue A", "2026-12-14", "14:00", "10:00"));
        assertThat(c.complete()).isTrue();
        assertThat(c.debutCreneau()).isNull();
        assertThat(c.finCreneau()).isNull();
        assertThat(c.alertes()).containsExactly("Le début du créneau doit être avant la fin");
    }

    @Test
    void uneHeureIllisibleEstIgnoreeEtSignalee() {
        var c = convertir(extraite("A", "1 rue A", "2026-12-14", "le matin", ""));
        assertThat(c.complete()).isTrue();
        assertThat(c.debutCreneau()).isNull();
        assertThat(c.alertes()).containsExactly("Heure de début de créneau illisible, ignorée : le matin");
    }

    @Test
    void supporteUneReponseVideOuIncomplete() {
        var proposition = PropositionImportIa.depuis(new ExtractionIa(null, null), AUJOURDHUI);
        assertThat(proposition.commandes()).isEmpty();
        assertThat(proposition.remarques()).isEmpty();
    }

    @Test
    void lEmailProposeParLIaEstNormaliseOuEcarte() {
        var valide = convertir(new CommandeExtraite("Café", " Julie@Cafe.FR ", "", "1 rue A, Lyon", "2026-12-14", "", "", "",
            List.of()));
        assertThat(valide.clientEmail()).isEqualTo("julie@cafe.fr");

        var invalide = convertir(new CommandeExtraite("Café", "julie at cafe", "", "1 rue A, Lyon", "2026-12-14", "", "",
            "", List.of()));
        assertThat(invalide.clientEmail()).isNull();
        assertThat(invalide.complete()).isTrue();
        assertThat(invalide.alertes()).contains("Adresse e-mail illisible « julie at cafe » : non reprise");
    }
}
