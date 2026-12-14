package com.tournees.tournees;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.tournees.commandes.CommandeService;
import com.tournees.commandes.Coordonnees;
import com.tournees.tenants.ChauffeurService;
import com.tournees.tenants.ChauffeurService.ChauffeurView;
import com.tournees.tenants.CurrentTenant;
import com.tournees.tenants.EntrepriseService;
import com.tournees.tenants.EntrepriseService.Depot;
import com.tournees.tournees.SuiviDuJour.ArretSuivi;
import com.tournees.tournees.SuiviDuJour.PointCarte;
import com.tournees.tournees.SuiviDuJour.Position;
import com.tournees.tournees.SuiviDuJour.TourneeSuivie;
import com.tournees.vehicules.VehiculeService;
import com.tournees.vehicules.VehiculeView;
import org.springframework.stereotype.Service;

/** Assemble la carte de suivi du gérant (lecture seule, appelée toutes les 30 s par le back-office). */
@Service
public class SuiviCarteService {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private final TourneeService tournees;
    private final PositionChauffeurRepository positions;
    private final CommandeService commandes;
    private final ChauffeurService chauffeurs;
    private final VehiculeService vehicules;
    private final EntrepriseService entreprises;
    private final CurrentTenant currentTenant;

    SuiviCarteService(TourneeService tournees, PositionChauffeurRepository positions, CommandeService commandes,
                      ChauffeurService chauffeurs, VehiculeService vehicules, EntrepriseService entreprises,
                      CurrentTenant currentTenant) {
        this.tournees = tournees;
        this.positions = positions;
        this.commandes = commandes;
        this.chauffeurs = chauffeurs;
        this.vehicules = vehicules;
        this.entreprises = entreprises;
        this.currentTenant = currentTenant;
    }

    public SuiviDuJour suivi(LocalDate date) {
        UUID tenantId = currentTenant.tenantId();
        List<TourneeView> duJour = tournees.listerPourLe(date);

        Map<UUID, String> nomsChauffeurs = chauffeurs.lister(tenantId).stream()
            .collect(Collectors.toMap(ChauffeurView::id, ChauffeurView::nom));
        Map<UUID, String> immatriculations = vehicules.lister().stream()
            .collect(Collectors.toMap(VehiculeView::id, VehiculeView::immatriculation));
        // Seules les positions de la journée suivie comptent : une position de la veille n'indique
        // pas où est le chauffeur aujourd'hui
        Map<UUID, Position> dernieres = positions.dernieresParChauffeurEntre(tenantId,
                date.atStartOfDay(PARIS).toInstant(), date.plusDays(1).atStartOfDay(PARIS).toInstant()).stream()
            .collect(Collectors.toMap(PositionChauffeur::getChauffeurId,
                p -> new Position(p.getLatitude(), p.getLongitude(), p.getPrecisionMetres(), p.getHorodatage()),
                (a, b) -> a.horodatage().isAfter(b.horodatage()) ? a : b));
        Map<UUID, Coordonnees> coordonnees = commandes.coordonneesDesCommandes(tenantId,
            duJour.stream().flatMap(t -> t.arrets().stream()).map(TourneeView.ArretView::commandeId).toList());

        List<TourneeSuivie> suivies = duJour.stream()
            .map(t -> new TourneeSuivie(
                t.id(),
                t.chauffeurId(),
                nomsChauffeurs.getOrDefault(t.chauffeurId(), "Chauffeur"),
                t.vehiculeId() == null ? null : immatriculations.get(t.vehiculeId()),
                t.statut(),
                t.progression(),
                dernieres.get(t.chauffeurId()),
                t.arrets().stream().map(a -> arret(a, coordonnees.get(a.commandeId()))).toList()))
            .toList();

        return new SuiviDuJour(date, depot(tenantId), suivies);
    }

    private static ArretSuivi arret(TourneeView.ArretView a, Coordonnees c) {
        return new ArretSuivi(a.id(), a.rang(), a.clientNom(), a.adresse(), a.statut(), a.debutCreneau(),
            a.finCreneau(), a.eta(), a.livreLe(), c == null ? null : c.latitude(), c == null ? null : c.longitude());
    }

    private PointCarte depot(UUID tenantId) {
        Depot depot = entreprises.depot(tenantId);
        return depot.estLocalise() ? new PointCarte(depot.adresse(), depot.latitude(), depot.longitude()) : null;
    }
}
