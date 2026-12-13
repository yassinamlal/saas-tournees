package com.tournees.optimisation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import com.tournees.optimisation.OsrmCalculTrajets.PointRattache;

import org.junit.jupiter.api.Test;

class OsrmCalculTrajetsTest {

    @Test
    void unPointLoinDeToutesLesRoutesEstHorsCarte() {
        // Réponse réelle d'OSRM (carte Rhône-Alpes) pour Bellecour puis une adresse de l'Essonne
        List<PointRattache> sources = List.of(new PointRattache(75.3), new PointRattache(292_715.5));
        assertThat(OsrmCalculTrajets.horsCarte(sources)).containsExactly(1);
    }

    @Test
    void sansInformationAucunPointNEstHorsCarte() {
        assertThat(OsrmCalculTrajets.horsCarte(null)).isEmpty();
        assertThat(OsrmCalculTrajets.horsCarte(Arrays.asList(null, new PointRattache(null)))).isEmpty();
    }
}
