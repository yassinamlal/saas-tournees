package com.tournees.tournees;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import com.tournees.tenants.ChauffeurService;
import com.tournees.tenants.ChauffeurService.ChauffeurView;
import com.tournees.tenants.CurrentTenant;
import com.tournees.tournees.CalculIndicateurs.Ligne;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Tableau de bord du gérant : indicateurs de livraison sur une période. */
@Service
public class TableauDeBordService {

    /** Au-delà, le graphique par jour devient illisible et la requête lourde. */
    static final int JOURS_MAX = 92;

    private final TourneeRepository tournees;
    private final IncidentRepository incidents;
    private final ChauffeurService chauffeurs;
    private final CurrentTenant currentTenant;

    TableauDeBordService(TourneeRepository tournees, IncidentRepository incidents, ChauffeurService chauffeurs,
                         CurrentTenant currentTenant) {
        this.tournees = tournees;
        this.incidents = incidents;
        this.chauffeurs = chauffeurs;
        this.currentTenant = currentTenant;
    }

    @Transactional(readOnly = true)
    public TableauDeBord calculer(LocalDate du, LocalDate au) {
        if (au.isBefore(du)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fin de la période est avant son début");
        }
        if (ChronoUnit.DAYS.between(du, au) >= JOURS_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Période trop longue (" + JOURS_MAX + " jours maximum)");
        }
        UUID tenantId = currentTenant.tenantId();
        List<Tournee> trouvees = tournees.avecArretsEntre(tenantId, du, au);

        List<UUID> echecs = trouvees.stream().flatMap(t -> t.getArrets().stream())
            .filter(a -> a.getStatut() == StatutArret.ECHEC).map(Arret::getId).toList();
        // Dernier incident de chaque arrêt non livré
        Map<UUID, String> motifs = echecs.isEmpty() ? Map.of() : incidents.findByArretIdIn(echecs).stream()
            .collect(Collectors.groupingBy(Incident::getArretId,
                Collectors.collectingAndThen(Collectors.maxBy(Comparator.comparing(Incident::getHorodatage)),
                    i -> i.map(x -> x.getType().name()).orElse(null))));

        List<Ligne> lignes = trouvees.stream().flatMap(t -> t.getArrets().stream().map(a -> new Ligne(t.getId(),
                t.getChauffeurId(), t.getDateTournee(), a.getStatut(), a.getEta(), a.getLivreLe(), a.getDebutCreneau(),
                a.getFinCreneau(), motifs.get(a.getId()))))
            .toList();
        Map<UUID, String> noms = chauffeurs.lister(tenantId).stream()
            .collect(Collectors.toMap(ChauffeurView::id, ChauffeurView::nom, (a, b) -> a));

        return new TableauDeBord(du, au, CalculIndicateurs.indicateurs(lignes),
            CalculIndicateurs.parJour(lignes, du, au), CalculIndicateurs.echecsParMotif(lignes),
            CalculIndicateurs.parChauffeur(lignes, noms));
    }
}
