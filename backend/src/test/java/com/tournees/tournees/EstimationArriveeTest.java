package com.tournees.tournees;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import com.tournees.tournees.EstimationArrivee.Etape;
import org.junit.jupiter.api.Test;

/** Heure d'arrivée annoncée au client : sans Spring ni Docker. */
class EstimationArriveeTest {

    static final Instant H9 = Instant.parse("2026-12-16T08:00:00Z");
    static final Instant H10 = Instant.parse("2026-12-16T09:00:00Z");
    static final Instant H11 = Instant.parse("2026-12-16T10:00:00Z");

    @Test
    void avantLaTourneeLHeurePrevueEstAnnoncee() {
        var moi = new Etape(2, H10, null);
        var tournee = List.of(new Etape(1, H9, null), moi);

        assertThat(EstimationArrivee.estimer(moi, tournee, H9.minusSeconds(3600))).isEqualTo(H10);
    }

    @Test
    void leRetardDuDernierArretTermineDecaleLesSuivants() {
        var moi = new Etape(3, H11, null);
        var tournee = List.of(
            new Etape(1, H9, H9.plusSeconds(5 * 60)),
            new Etape(2, H10, H10.plusSeconds(20 * 60)),   // livré avec 20 min de retard
            moi);

        assertThat(EstimationArrivee.estimer(moi, tournee, H10.plusSeconds(21 * 60)))
            .isEqualTo(H11.plusSeconds(20 * 60));
    }

    @Test
    void uneAvanceRapprocheLHeureEtUneEstimationPasseeDevientMaintenant() {
        var moi = new Etape(2, H11, null);
        var enAvance = List.of(new Etape(1, H10, H10.minusSeconds(15 * 60)), moi);
        assertThat(EstimationArrivee.estimer(moi, enAvance, H10)).isEqualTo(H11.minusSeconds(15 * 60));

        var maintenant = H11.plusSeconds(10 * 60);
        assertThat(EstimationArrivee.estimer(moi, List.of(new Etape(1, H10, null), moi), maintenant))
            .isEqualTo(maintenant);
    }

    @Test
    void rienAAnnoncerSansHeurePrevueOuUneFoisTermine() {
        assertThat(EstimationArrivee.estimer(new Etape(1, null, null), List.of(), H9)).isNull();
        assertThat(EstimationArrivee.estimer(new Etape(1, H9, H9), List.of(), H9)).isNull();
    }
}
