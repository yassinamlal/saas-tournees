package com.tournees.tournees;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.tournees.tournees.CalculIndicateurs.Ligne;
import org.junit.jupiter.api.Test;

/** Indicateurs du tableau de bord : sans Spring ni Docker. */
class CalculIndicateursTest {

    static final UUID T1 = UUID.randomUUID();
    static final UUID T2 = UUID.randomUUID();
    static final UUID KARIM = UUID.randomUUID();
    static final UUID SARAH = UUID.randomUUID();
    static final LocalDate LUNDI = LocalDate.of(2026, 12, 14);
    static final LocalDate MARDI = LUNDI.plusDays(1);
    static final LocalTime H10 = LocalTime.of(10, 0);
    static final LocalTime H12 = LocalTime.of(12, 0);

    /** Livrée à hhmm (heure de Paris, en hiver UTC+1), prévue à etaHhmm. */
    static Ligne livree(UUID tournee, UUID chauffeur, LocalDate date, String hhmm, String etaHhmm) {
        return new Ligne(tournee, chauffeur, date, StatutArret.LIVRE, paris(date, etaHhmm), paris(date, hhmm), H10, H12,
            null);
    }

    static Instant paris(LocalDate date, String hhmm) {
        return date.atTime(LocalTime.parse(hhmm)).atZone(CalculIndicateurs.PARIS).toInstant();
    }

    static Ligne echec(UUID tournee, UUID chauffeur, LocalDate date, String motif) {
        return new Ligne(tournee, chauffeur, date, StatutArret.ECHEC, null, null, null, null, motif);
    }

    static final List<Ligne> LIGNES = List.of(
        livree(T1, KARIM, LUNDI, "10:30", "10:20"),    // dans le créneau, 10 min de retard
        livree(T1, KARIM, LUNDI, "12:40", "12:00"),    // hors créneau, 40 min de retard
        echec(T1, KARIM, LUNDI, "CLIENT_ABSENT"),
        echec(T1, KARIM, LUNDI, "CLIENT_ABSENT"),
        new Ligne(T1, KARIM, LUNDI, StatutArret.ANNULE, null, null, null, null, null),
        livree(T2, SARAH, MARDI, "11:00", "11:10"),     // en avance de 10 min
        echec(T2, SARAH, MARDI, "ADRESSE_INTROUVABLE"),
        new Ligne(T2, SARAH, MARDI, StatutArret.PLANIFIE, null, null, null, null, null));

    @Test
    void calculeLesTauxSurLaPeriode() {
        var i = CalculIndicateurs.indicateurs(LIGNES);

        assertThat(i.tournees()).isEqualTo(2);
        assertThat(i.arrets()).isEqualTo(7);              // l'arrêt annulé ne compte pas
        assertThat(i.livrees()).isEqualTo(3);
        assertThat(i.nonLivrees()).isEqualTo(3);
        assertThat(i.enAttente()).isEqualTo(1);
        assertThat(i.tauxReussite()).isEqualTo(50.0);
        assertThat(i.ponctualite()).isEqualTo(66.7);       // 2 livraisons sur 3 dans le créneau
        assertThat(i.ecartMoyenMinutes()).isEqualTo(13);   // (10 + 40 - 10) / 3
    }

    @Test
    void sansRienAMesurerLesTauxSontNuls() {
        var i = CalculIndicateurs.indicateurs(List.of());
        assertThat(i.tauxReussite()).isNull();
        assertThat(i.ponctualite()).isNull();
        assertThat(i.ecartMoyenMinutes()).isNull();
    }

    @Test
    void repartitParJourMotifEtChauffeur() {
        var jours = CalculIndicateurs.parJour(LIGNES, LUNDI.minusDays(1), MARDI);
        assertThat(jours).extracting(TableauDeBord.Jour::date).containsExactly(LUNDI.minusDays(1), LUNDI, MARDI);
        assertThat(jours.get(0).livrees()).isZero();
        assertThat(jours.get(1)).isEqualTo(new TableauDeBord.Jour(LUNDI, 2, 2, 0));
        assertThat(jours.get(2)).isEqualTo(new TableauDeBord.Jour(MARDI, 1, 1, 1));

        assertThat(CalculIndicateurs.echecsParMotif(LIGNES)).containsExactly(
            new TableauDeBord.MotifEchec("CLIENT_ABSENT", 2), new TableauDeBord.MotifEchec("ADRESSE_INTROUVABLE", 1));

        var chauffeurs = CalculIndicateurs.parChauffeur(LIGNES, Map.of(KARIM, "Karim"));
        assertThat(chauffeurs).extracting(TableauDeBord.Chauffeur::nom).containsExactly("Karim", "Chauffeur inconnu");
        assertThat(chauffeurs.get(0).indicateurs().tauxReussite()).isEqualTo(50.0);
        assertThat(chauffeurs.get(1).indicateurs().ecartMoyenMinutes()).isEqualTo(-10);
    }
}
