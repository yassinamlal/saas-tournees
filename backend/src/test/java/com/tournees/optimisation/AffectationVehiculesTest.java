package com.tournees.optimisation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import com.tournees.optimisation.PropositionTournees.ArretPropose;
import com.tournees.optimisation.PropositionTournees.TourneeProposee;
import com.tournees.vehicules.VehiculeView;

import org.junit.jupiter.api.Test;

class AffectationVehiculesTest {

    static TourneeProposee tournee(String chauffeur, int arrets) {
        ArretPropose arret = new ArretPropose(UUID.randomUUID(), "Client", "Adresse", null, null, null, 0);
        return new TourneeProposee(UUID.nameUUIDFromBytes(chauffeur.getBytes()), chauffeur, null, null, null, null, 0, 0,
            Collections.nCopies(arrets, arret));
    }

    static PropositionTournees proposition(TourneeProposee... tournees) {
        return new PropositionTournees(LocalDate.of(2033, 1, 10), List.of(tournees), List.of(), List.of(), false, true);
    }

    @Test
    void lePlusGrandVehiculeVaALaTourneeLaPlusLongue() {
        VehiculeView grand = new VehiculeView(UUID.randomUUID(), "GR-350-00", 3500);
        VehiculeView petit = new VehiculeView(UUID.randomUUID(), "PT-120-00", 1200);

        PropositionTournees p = OptimisationService.affecterVehicules(
            proposition(tournee("Courte", 2), tournee("Longue", 6)), List.of(grand, petit));

        // L'ordre des tournées ne change pas
        assertThat(p.tournees()).extracting(TourneeProposee::chauffeurNom).containsExactly("Courte", "Longue");
        assertThat(p.tournees()).extracting(TourneeProposee::immatriculation).containsExactly("PT-120-00", "GR-350-00");
        assertThat(p.remarques()).isEmpty();
    }

    @Test
    void sansAssezDeVehiculesUneTourneeEnResteSansEtCEstSignale() {
        VehiculeView seul = new VehiculeView(UUID.randomUUID(), "AB-123-CD", 1200);

        PropositionTournees p = OptimisationService.affecterVehicules(
            proposition(tournee("A", 3), tournee("B", 1)), List.of(seul));

        assertThat(p.tournees().get(0).vehiculeId()).isEqualTo(seul.id());
        assertThat(p.tournees().get(1).vehiculeId()).isNull();
        assertThat(p.remarques()).singleElement().asString().startsWith("1 tournée(s) sans véhicule");
    }
}
