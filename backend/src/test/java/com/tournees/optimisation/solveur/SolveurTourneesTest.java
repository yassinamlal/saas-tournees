package com.tournees.optimisation.solveur;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ai.timefold.solver.core.api.score.buildin.hardsoftlong.HardSoftLongScore;
import ai.timefold.solver.core.api.solver.SolutionManager;
import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;

import org.junit.jupiter.api.Test;

/**
 * Le modèle Timefold seul, sur une ligne droite : dépôt en 0, clients aux kilomètres 1 à n,
 * une minute de trajet par kilomètre.
 */
class SolveurTourneesTest {

    static final long H8 = 8 * 3600;

    final SolverFactory<PlanTournees> solveurs = SolverFactory.create(new SolverConfig()
        .withSolutionClass(PlanTournees.class)
        .withEntityClasses(VehiculeTournee.class, Visite.class)
        .withConstraintProviderClass(ContraintesTournees.class)
        .withTerminationConfig(new TerminationConfig()
            .withSpentLimit(Duration.ofSeconds(3))
            .withUnimprovedSpentLimit(Duration.ofMillis(500))));

    /** Points 0..n alignés : trajet de i à j = |i - j| minutes et |i - j| km. */
    static Matrice ligneDroite(int n) {
        long[][] s = new long[n + 1][n + 1];
        long[][] m = new long[n + 1][n + 1];
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n; j++) {
                s[i][j] = Math.abs(i - j) * 60L;
                m[i][j] = Math.abs(i - j) * 1000L;
            }
        }
        return new Matrice(s, m);
    }

    static Visite visite(int index, Long debut, Long fin, Matrice matrice) {
        return new Visite(UUID.randomUUID(), index, debut, fin, 5 * 60, matrice);
    }

    @Test
    void sansCreneauLeSolveurSuitLaLigneDansLOrdre() {
        Matrice matrice = ligneDroite(4);
        List<Visite> visites = new ArrayList<>();
        // Données volontairement mélangées
        for (int i : new int[] {3, 1, 4, 2}) {
            visites.add(visite(i, null, null, matrice));
        }
        var vehicule = new VehiculeTournee(UUID.randomUUID(), 0, H8, matrice);

        PlanTournees solution = solveurs.buildSolver().solve(new PlanTournees(List.of(vehicule), visites));

        var resultat = solution.getVehicules().get(0);
        List<Integer> ordre = resultat.getVisites().stream().map(Visite::getIndex).toList();
        assertThat(ordre).isIn(List.of(1, 2, 3, 4), List.of(4, 3, 2, 1));
        assertThat(solution.getScore()).isEqualTo(HardSoftLongScore.of(0, -8 * 60));
        assertThat(resultat.metres()).isEqualTo(8000);
    }

    @Test
    void lesCreneauxImposentLOrdreQuandIlsLeDemandent() {
        Matrice matrice = ligneDroite(3);
        // Le client le plus loin doit être livré en premier, avant 8 h 10
        List<Visite> visites = List.of(
            visite(1, null, null, matrice),
            visite(2, null, null, matrice),
            visite(3, null, H8 + 10 * 60, matrice));
        var vehicule = new VehiculeTournee(UUID.randomUUID(), 0, H8, matrice);

        PlanTournees solution = solveurs.buildSolver().solve(new PlanTournees(List.of(vehicule), visites));

        assertThat(solution.getScore().isFeasible()).isTrue();
        List<Integer> ordre = solution.getVehicules().get(0).getVisites().stream().map(Visite::getIndex).toList();
        assertThat(ordre).containsExactly(3, 2, 1);
    }

    @Test
    void unChauffeurQuiArriveAvantLeCreneauAttendSonOuverture() {
        Matrice matrice = ligneDroite(1);
        Visite v = visite(1, H8 + 3600, null, matrice);
        var vehicule = new VehiculeTournee(UUID.randomUUID(), 0, H8, matrice);
        vehicule.setVisites(new ArrayList<>(List.of(v)));
        var plan = new PlanTournees(List.of(vehicule), List.of(v));

        SolutionManager.create(solveurs).update(plan);

        assertThat(v.getArrivee()).isEqualTo(H8 + 60);
        assertThat(v.debutService()).isEqualTo(H8 + 3600);
        // départ 9 h 05, retour 9 h 06
        assertThat(vehicule.retourDepot()).isEqualTo(H8 + 3600 + 5 * 60 + 60);
    }

    @Test
    void unRetardEstPenaliseALaMinute() {
        Matrice matrice = ligneDroite(2);
        // Ordre imposé 1 puis 2 ; le 2 devait être livré avant 8 h 01 : arrivée 8 h 07 → 6 min de retard
        Visite v1 = visite(1, null, null, matrice);
        Visite v2 = visite(2, null, H8 + 60, matrice);
        var vehicule = new VehiculeTournee(UUID.randomUUID(), 0, H8, matrice);
        vehicule.setVisites(new ArrayList<>(List.of(v1, v2)));
        var plan = new PlanTournees(List.of(vehicule), List.of(v1, v2));

        SolutionManager.create(solveurs).update(plan);

        assertThat(v2.retardSecondes()).isEqualTo(6 * 60);
        assertThat(plan.getScore()).isEqualTo(HardSoftLongScore.of(-6, -4 * 60));
    }

    @Test
    void deuxChauffeursSePartagentDesCreneauxIncompatibles() {
        Matrice matrice = ligneDroite(20);
        // Deux clients à 20 min l'un de l'autre, à livrer tous deux entre 8 h et 8 h 12 : il faut deux chauffeurs
        List<Visite> visites = List.of(visite(10, null, H8 + 12 * 60, matrice), visite(1, null, H8 + 12 * 60, matrice));
        List<VehiculeTournee> vehicules = List.of(
            new VehiculeTournee(UUID.randomUUID(), 0, H8, matrice),
            new VehiculeTournee(UUID.randomUUID(), 0, H8, matrice));

        PlanTournees solution = solveurs.buildSolver().solve(new PlanTournees(vehicules, visites));

        assertThat(solution.getScore().isFeasible()).isTrue();
        assertThat(solution.getVehicules()).allMatch(t -> t.getVisites().size() == 1);
    }
}
