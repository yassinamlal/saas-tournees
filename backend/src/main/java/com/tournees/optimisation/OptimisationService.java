package com.tournees.optimisation;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;

import com.tournees.commandes.CommandeALivrer;
import com.tournees.commandes.CommandeService;
import com.tournees.optimisation.CalculTrajets.Point;
import com.tournees.optimisation.CalculTrajets.Trajets;
import com.tournees.optimisation.PropositionTournees.ArretPropose;
import com.tournees.optimisation.PropositionTournees.CommandeEcartee;
import com.tournees.optimisation.PropositionTournees.TourneeProposee;
import com.tournees.optimisation.solveur.ContraintesTournees;
import com.tournees.optimisation.solveur.Matrice;
import com.tournees.optimisation.solveur.PlanTournees;
import com.tournees.optimisation.solveur.VehiculeTournee;
import com.tournees.optimisation.solveur.Visite;
import com.tournees.tenants.ChauffeurService;
import com.tournees.tenants.ChauffeurService.ChauffeurView;
import com.tournees.tenants.CurrentTenant;
import com.tournees.tenants.EntrepriseService;
import com.tournees.tenants.EntrepriseService.Depot;
import com.tournees.tournees.TourneeService;
import com.tournees.tournees.TourneeView;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * API publique du module optimisation : répartit les commandes à planifier d'une date entre
 * les chauffeurs disponibles et ordonne leurs arrêts (Timefold), avec les temps de trajet d'OSRM.
 */
@Service
public class OptimisationService {

    private final CurrentTenant currentTenant;
    private final EntrepriseService entreprises;
    private final ChauffeurService chauffeurs;
    private final CommandeService commandes;
    private final TourneeService tournees;
    private final CalculTrajets calculTrajets;
    private final SolverFactory<PlanTournees> solveurs;

    OptimisationService(CurrentTenant currentTenant, EntrepriseService entreprises, ChauffeurService chauffeurs,
                        CommandeService commandes, TourneeService tournees, CalculTrajets calculTrajets,
                        @Value("${tournees.optimisation.duree-max:10s}") Duration dureeMax,
                        @Value("${tournees.optimisation.sans-amelioration:2s}") Duration sansAmelioration) {
        this.currentTenant = currentTenant;
        this.entreprises = entreprises;
        this.chauffeurs = chauffeurs;
        this.commandes = commandes;
        this.tournees = tournees;
        this.calculTrajets = calculTrajets;
        this.solveurs = SolverFactory.create(new SolverConfig()
            .withSolutionClass(PlanTournees.class)
            .withEntityClasses(VehiculeTournee.class, Visite.class)
            .withConstraintProviderClass(ContraintesTournees.class)
            .withTerminationConfig(new TerminationConfig()
                .withSpentLimit(dureeMax)
                .withUnimprovedSpentLimit(sansAmelioration)));
    }

    public PropositionTournees proposer(LocalDate date) {
        UUID tenantId = currentTenant.tenantId();

        Depot depot = entreprises.depot(tenantId);
        if (!depot.estLocalise()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Position du dépôt inconnue : renseigne-la avant d'optimiser les tournées");
        }

        // Un chauffeur qui a déjà une tournée ce jour-là n'en reçoit pas une seconde :
        // son application n'affiche qu'une tournée par jour
        Set<UUID> occupes = tournees.listerPourLe(date).stream().map(TourneeView::chauffeurId).collect(Collectors.toSet());
        List<ChauffeurView> disponibles = chauffeurs.lister(tenantId).stream()
            .filter(c -> !occupes.contains(c.id()))
            .toList();

        List<String> remarques = new ArrayList<>();
        if (!occupes.isEmpty()) {
            remarques.add(occupes.size() + " chauffeur(s) ont déjà une tournée ce jour-là et ne sont pas pris en compte");
        }

        List<CommandeALivrer> aPlanifier = commandes.aPlanifierAvecPosition(tenantId, date);
        List<CommandeEcartee> ecartees = new ArrayList<>();
        List<CommandeALivrer> localisees = new ArrayList<>();
        for (CommandeALivrer c : aPlanifier) {
            if (c.estLocalisee()) {
                localisees.add(c);
            } else {
                ecartees.add(new CommandeEcartee(c.id(), c.clientNom(), c.adresse(),
                    "Adresse introuvable : corrige-la pour pouvoir planifier cette commande"));
            }
        }

        if (localisees.isEmpty()) {
            return new PropositionTournees(date, List.of(), ecartees, remarques, false, true);
        }
        if (disponibles.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, occupes.isEmpty()
                ? "Aucun chauffeur enregistré : ajoute un chauffeur avant d'optimiser les tournées"
                : "Aucun chauffeur disponible ce jour-là : tous ont déjà une tournée. Choisis une autre date ou ajoute un chauffeur");
        }

        Trajets trajets = calculer(depot, localisees);
        if (trajets.horsCarte().contains(0)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Le dépôt est en dehors de la carte chargée dans OSRM : prépare la carte de ta région (infra/osrm/README.md)");
        }
        if (!trajets.horsCarte().isEmpty()) {
            // Leurs temps de trajet seraient faux : on les écarte et on recalcule sans elles
            List<CommandeALivrer> horsZone = trajets.horsCarte().stream().map(i -> localisees.get(i - 1)).toList();
            horsZone.forEach(c -> ecartees.add(new CommandeEcartee(c.id(), c.clientNom(), c.adresse(),
                "Adresse en dehors de la carte routière chargée (OSRM) : vérifie l'adresse ou prépare la carte de cette région")));
            localisees.removeAll(horsZone);
            if (localisees.isEmpty()) {
                return new PropositionTournees(date, List.of(), ecartees, remarques, false, true);
            }
            trajets = calculer(depot, localisees);
        }
        Matrice matrice = new Matrice(trajets.secondes(), trajets.metres());

        List<Visite> visites = new ArrayList<>();
        for (int i = 0; i < localisees.size(); i++) {
            CommandeALivrer c = localisees.get(i);
            visites.add(new Visite(c.id(), i + 1, secondes(c.debutCreneau()), secondes(c.finCreneau()),
                c.tempsServiceMinutes() * 60L, matrice));
        }
        long depart = depot.debutJournee().toSecondOfDay();
        List<VehiculeTournee> vehicules = disponibles.stream()
            .map(ch -> new VehiculeTournee(ch.id(), 0, depart, matrice))
            .toList();

        PlanTournees solution = solveurs.buildSolver().solve(new PlanTournees(vehicules, visites));

        if (trajets.estimes()) {
            remarques.add("Calculateur d'itinéraires (OSRM) injoignable : temps de trajet estimés à vol d'oiseau");
        }
        return versProposition(date, solution, disponibles, localisees, ecartees, remarques, trajets.estimes());
    }

    /** Point 0 : le dépôt ; point i : la commande localisees[i - 1]. */
    private Trajets calculer(Depot depot, List<CommandeALivrer> localisees) {
        List<Point> points = new ArrayList<>();
        points.add(new Point(depot.latitude(), depot.longitude()));
        localisees.forEach(c -> points.add(new Point(c.latitude(), c.longitude())));
        return calculTrajets.calculer(points);
    }

    private static PropositionTournees versProposition(LocalDate date, PlanTournees solution, List<ChauffeurView> disponibles,
                                                       List<CommandeALivrer> localisees, List<CommandeEcartee> ecartees,
                                                       List<String> remarques, boolean trajetsEstimes) {
        Map<UUID, String> noms = disponibles.stream().collect(Collectors.toMap(ChauffeurView::id, ChauffeurView::nom));
        Map<UUID, CommandeALivrer> parId = localisees.stream().collect(Collectors.toMap(CommandeALivrer::id, Function.identity()));

        List<TourneeProposee> proposees = new ArrayList<>();
        Set<UUID> placees = new HashSet<>();
        for (VehiculeTournee v : solution.getVehicules()) {
            if (v.getVisites().isEmpty()) {
                continue;
            }
            List<ArretPropose> arrets = new ArrayList<>();
            for (Visite visite : v.getVisites()) {
                CommandeALivrer c = parId.get(visite.getCommandeId());
                placees.add(c.id());
                arrets.add(new ArretPropose(c.id(), c.clientNom(), c.adresse(), heure(visite.debutService()),
                    c.debutCreneau(), c.finCreneau(), (visite.retardSecondes() + 59) / 60));
            }
            proposees.add(new TourneeProposee(v.getChauffeurId(), noms.get(v.getChauffeurId()), heure(v.getDepart()),
                heure(v.retourDepot()), Math.round(v.metres() / 100.0) / 10.0, Math.round(v.secondesDeTrajet() / 60.0), arrets));
        }

        // Ne devrait pas arriver (toutes les visites sont affectées), mais on ne perd jamais une commande en silence
        localisees.stream()
            .filter(c -> !placees.contains(c.id()))
            .forEach(c -> ecartees.add(new CommandeEcartee(c.id(), c.clientNom(), c.adresse(), "Non affectée par l'optimisation")));

        boolean realisable = solution.getScore() != null && solution.getScore().isFeasible();
        if (!realisable) {
            remarques.add("Certains créneaux ne peuvent pas être tenus ou une journée dépasse "
                + ContraintesTournees.DUREE_MAX_JOURNEE / 3600 + " h : ajoute un chauffeur ou déplace des commandes");
        }
        return new PropositionTournees(date, proposees, ecartees, remarques, trajetsEstimes, realisable);
    }

    private static Long secondes(LocalTime heure) {
        return heure == null ? null : (long) heure.toSecondOfDay();
    }

    /** Une tournée qui finirait après minuit est affichée à 23:59 (la contrainte de durée la signale). */
    private static LocalTime heure(Long secondes) {
        if (secondes == null) {
            return null;
        }
        return LocalTime.ofSecondOfDay(Math.min(secondes, LocalTime.MAX.toSecondOfDay()));
    }
}
