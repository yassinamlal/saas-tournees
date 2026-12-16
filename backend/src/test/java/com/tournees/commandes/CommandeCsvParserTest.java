package com.tournees.commandes;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

/**
 * Tests unitaires de l'analyse CSV : ni Spring, ni Docker, ils tournent en quelques millisecondes.
 */
class CommandeCsvParserTest {

    private static CommandeCsvParser.Analyse analyser(String csv) {
        return CommandeCsvParser.analyser(csv.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void litUnFichierExcelFrancais() {
        var analyse = analyser("""
            Client;Adresse;Date;Début;Fin;Notes
            Restaurant Le Midi;12 rue de la Paix, 75002 Paris;15/12/2026;8h00;10h00;Entrée de service
            Brasserie du Port;3 quai Est, 13002 Marseille;15/12/2026;9:30;11:00;
            """);

        assertThat(analyse.erreurs()).isEmpty();
        assertThat(analyse.lignesLues()).isEqualTo(2);
        assertThat(analyse.commandes()).hasSize(2);

        var premiere = analyse.commandes().get(0);
        assertThat(premiere.clientNom()).isEqualTo("Restaurant Le Midi");
        assertThat(premiere.adresse()).isEqualTo("12 rue de la Paix, 75002 Paris");
        assertThat(premiere.dateLivraison()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(premiere.debutCreneau()).isEqualTo(LocalTime.of(8, 0));
        assertThat(premiere.finCreneau()).isEqualTo(LocalTime.of(10, 0));
        assertThat(premiere.notes()).isEqualTo("Entrée de service");
        assertThat(analyse.commandes().get(1).notes()).isNull();
    }

    @Test
    void litUnFichierAvecVirgulesGuillemetsEtDatesIso() {
        var analyse = analyser("""
            client,adresse,date_livraison,latitude,longitude
            "Café ""Chez Lulu""\","5 avenue Foch, Lyon",2026-12-15,"45,764",4.8357
            """);

        assertThat(analyse.erreurs()).isEmpty();
        var commande = analyse.commandes().get(0);
        assertThat(commande.clientNom()).isEqualTo("Café \"Chez Lulu\"");
        assertThat(commande.adresse()).isEqualTo("5 avenue Foch, Lyon");
        assertThat(commande.latitude()).isEqualTo(45.764);
        assertThat(commande.longitude()).isEqualTo(4.8357);
    }

    @Test
    void accepteUnBomEtUnFichierWindows1252() {
        String csv = "client;adresse;date\r\nCrêperie Bréhat;1 rue Hélène;15/12/2026\r\n";
        byte[] windows1252 = csv.getBytes(Charset.forName("windows-1252"));
        byte[] utf8AvecBom = ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8);

        assertThat(CommandeCsvParser.analyser(windows1252).commandes().get(0).clientNom()).isEqualTo("Crêperie Bréhat");
        assertThat(CommandeCsvParser.analyser(utf8AvecBom).commandes().get(0).clientNom()).isEqualTo("Crêperie Bréhat");
    }

    @Test
    void ignoreLesLignesVides() {
        var analyse = analyser("client;adresse;date\n\nA;B;15/12/2026\n;;\n");
        assertThat(analyse.erreurs()).isEmpty();
        assertThat(analyse.commandes()).hasSize(1);
    }

    @Test
    void signaleUneColonneObligatoireManquante() {
        var analyse = analyser("client;date\nA;15/12/2026\n");
        assertThat(analyse.erreurs()).singleElement()
            .satisfies(e -> {
                assertThat(e.ligne()).isEqualTo(1);
                assertThat(e.message()).contains("adresse");
            });
    }

    @Test
    void listeToutesLesErreursAvecLeurNumeroDeLigne() {
        var analyse = analyser("""
            client;adresse;date;debut;fin
            A;1 rue A;15/12/2026;08:00;10:00
            ;2 rue B;15/12/2026;;
            C;3 rue C;31/02/2026;;
            D;4 rue D;15/12/2026;midi;14:00
            E;5 rue E;15/12/2026;11:00;10:00
            """);

        assertThat(analyse.commandes()).hasSize(1);
        assertThat(analyse.erreurs())
            .extracting(RapportImport.ErreurLigne::ligne)
            .containsExactly(3, 4, 5, 6);
        assertThat(analyse.erreurs().get(0).message()).contains("client");
        assertThat(analyse.erreurs().get(1).message()).contains("Date invalide");
        assertThat(analyse.erreurs().get(2).message()).contains("Heure invalide");
        assertThat(analyse.erreurs().get(3).message()).contains("avant la fin");
    }

    @Test
    void compteLesLignesQuandUnChampContientUnRetourALaLigne() {
        var analyse = analyser("""
            client;adresse;date
            "Restaurant
            sur deux lignes";1 rue A;15/12/2026
            B;;15/12/2026
            """);

        assertThat(analyse.erreurs()).singleElement()
            .satisfies(e -> assertThat(e.ligne()).isEqualTo(4));
    }

    @Test
    void refuseUnFichierVide() {
        assertThat(analyser("").erreurs()).singleElement()
            .satisfies(e -> assertThat(e.message()).contains("vide"));
        assertThat(analyser("client;adresse;date\n").erreurs()).singleElement()
            .satisfies(e -> assertThat(e.message()).contains("Aucune commande"));
    }

    @Test
    void litLEmailDuClientEtRefuseUneAdresseInvalide() {
        var analyse = analyser("""
            Client;Adresse;Date;Courriel
            Café A;1 rue A, Lyon;15/12/2026; Contact@Cafe-A.fr
            Café B;2 rue B, Lyon;15/12/2026;
            Café C;3 rue C, Lyon;15/12/2026;pas-un-email
            """);

        assertThat(analyse.commandes()).hasSize(2);
        assertThat(analyse.commandes().get(0).clientEmail()).isEqualTo("contact@cafe-a.fr");
        assertThat(analyse.commandes().get(1).clientEmail()).isNull();
        assertThat(analyse.erreurs()).singleElement()
            .satisfies(e -> assertThat(e.message()).isEqualTo("Adresse e-mail invalide « pas-un-email »"));
    }

    @Test
    void litLeTelephoneDuClient() {
        var analyse = analyser("""
            Client;Adresse;Date;Téléphone
            Café A;1 rue A, Lyon;15/12/2026;06 12 34 56 78
            Café B;2 rue B, Lyon;15/12/2026;
            Café C;3 rue C, Lyon;15/12/2026;0612
            """);

        assertThat(analyse.commandes()).hasSize(2);
        assertThat(analyse.commandes().get(0).clientTelephone()).isEqualTo("+33612345678");
        assertThat(analyse.commandes().get(1).clientTelephone()).isNull();
        assertThat(analyse.erreurs()).singleElement()
            .satisfies(e -> assertThat(e.message()).isEqualTo("Numéro de téléphone invalide « 0612 »"));
    }
}
