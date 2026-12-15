package com.tournees.tournees;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.tournees.commandes.CommandeService;
import com.tournees.commandes.CommandeView;
import com.tournees.tenants.ChauffeurService;
import com.tournees.tenants.CurrentTenant;
import com.tournees.tournees.Evenements.IncidentDeclare;
import com.tournees.tournees.Evenements.LivraisonValidee;
import com.tournees.tournees.Evenements.TourneePlanifiee;
import com.tournees.tournees.TourneeView.ArretView;
import com.tournees.vehicules.VehiculeService;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TourneeService {

    private static final ZoneId FUSEAU = ZoneId.of("Europe/Paris");

    private final TourneeRepository tournees;
    private final ArretRepository arrets;
    private final PreuveLivraisonRepository preuves;
    private final IncidentRepository incidents;
    private final CommandeService commandeService;
    private final ChauffeurService chauffeurService;
    private final VehiculeService vehiculeService;
    private final CurrentTenant currentTenant;
    private final ApplicationEventPublisher events;

    TourneeService(TourneeRepository tournees, ArretRepository arrets, PreuveLivraisonRepository preuves,
                   IncidentRepository incidents, CommandeService commandeService,
                   ChauffeurService chauffeurService, VehiculeService vehiculeService,
                   CurrentTenant currentTenant,
                   ApplicationEventPublisher events) {
        this.tournees = tournees;
        this.arrets = arrets;
        this.preuves = preuves;
        this.incidents = incidents;
        this.commandeService = commandeService;
        this.chauffeurService = chauffeurService;
        this.vehiculeService = vehiculeService;
        this.currentTenant = currentTenant;
        this.events = events;
    }

    // ---------- Gérant ----------

    @Transactional
    public TourneeView creer(CreerTournee demande) {
        UUID tenantId = currentTenant.tenantId();
        if (!chauffeurService.appartientAuTenant(demande.chauffeurId(), tenantId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chauffeur inconnu dans cette entreprise");
        }
        if (demande.vehiculeId() != null && !vehiculeService.appartientAuTenant(demande.vehiculeId(), tenantId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Véhicule inconnu dans cette entreprise");
        }

        List<LocalTime> heures = demande.heuresPrevues();
        if (heures != null && heures.size() != demande.commandeIds().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Il faut une heure prévue par commande");
        }

        List<CommandeView> commandes = commandeService.reserverPourTournee(tenantId, demande.commandeIds());

        Tournee tournee = new Tournee(tenantId, demande.date(), demande.chauffeurId(), demande.vehiculeId());
        for (int i = 0; i < commandes.size(); i++) {
            CommandeView c = commandes.get(i);
            LocalTime heure = heures == null ? null : heures.get(i);
            Instant eta = heure == null ? null : demande.date().atTime(heure).atZone(FUSEAU).toInstant();
            tournee.ajouterArret(c.id(), c.clientNom(), c.adresse(), c.debutCreneau(), c.finCreneau(), eta);
        }
        tournees.save(tournee);

        events.publishEvent(new TourneePlanifiee(tournee.getId(), tenantId, tournee.getChauffeurId(),
            tournee.getDateTournee(), tournee.getArrets().size()));
        return TourneeView.of(tournee);
    }

    @Transactional(readOnly = true)
    public List<TourneeView> listerPourLe(LocalDate date) {
        return tournees.findByTenantIdAndDateTourneeOrderByCreeLe(currentTenant.tenantId(), date).stream()
            .map(TourneeView::of)
            .toList();
    }

    /** Tournée d'une entreprise donnée, sans utilisateur connecté (consommateurs Kafka). */
    @Transactional(readOnly = true)
    public Optional<TourneeView> detailPourEntreprise(UUID tenantId, UUID tourneeId) {
        return tournees.findByIdAndTenantId(tourneeId, tenantId).map(TourneeView::of);
    }

    @Transactional(readOnly = true)
    public TourneeView detail(UUID tourneeId) {
        return tournees.findByIdAndTenantId(tourneeId, currentTenant.tenantId())
            .map(TourneeView::of)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    // ---------- Chauffeur ----------

    @Transactional(readOnly = true)
    public TourneeView tourneeDuJour() {
        UUID chauffeurId = chauffeurConnecte();
        LocalDate aujourdHui = LocalDate.now(FUSEAU);
        return tournees.findFirstByChauffeurIdAndDateTourneeOrderByCreeLeDesc(chauffeurId, aujourdHui)
            .map(TourneeView::of)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aucune tournée aujourd'hui"));
    }

    @Transactional
    public ArretView livrer(UUID arretId, ValiderLivraison demande) {
        if (!demande.aUnePreuve()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Une photo ou une signature est obligatoire");
        }
        Arret arret = arretDuChauffeurConnecte(arretId);
        // Une preuve ne peut citer que des fichiers envoyés pour cet arrêt (POST /api/arrets/{id}/photo)
        String prefixe = SuiviChauffeurService.prefixeFichiers(arret.getTournee().getTenantId(), arret.getId());
        for (String cle : new String[] {demande.photoCle(), demande.signatureCle()}) {
            if (cle != null && !cle.isBlank() && !cle.startsWith(prefixe)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ce fichier n'appartient pas à cette livraison");
            }
        }
        Instant horodatage = demande.horodatage() != null ? demande.horodatage() : Instant.now();

        boolean nouvelleLivraison;
        try {
            nouvelleLivraison = arret.livrer(horodatage);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }

        // Envoi rejoué par l'app (hors ligne) : on renvoie l'état sans rien enregistrer de plus.
        if (nouvelleLivraison) {
            preuves.save(new PreuveLivraison(arret.getId(), demande, horodatage));
            events.publishEvent(new LivraisonValidee(arret.getId(), arret.getTournee().getId(),
                arret.getCommandeId(), arret.getTournee().getTenantId(), horodatage));
        }
        return ArretView.of(arret);
    }

    @Transactional
    public ArretView declarerIncident(UUID arretId, DeclarerIncident demande) {
        Incident.Type type;
        try {
            type = Incident.Type.valueOf(demande.type());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type d'incident inconnu : " + demande.type());
        }

        Arret arret = arretDuChauffeurConnecte(arretId);
        Instant horodatage = demande.horodatage() != null ? demande.horodatage() : Instant.now();
        try {
            arret.echouer();
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }

        incidents.save(new Incident(arret.getId(), type, demande.commentaire(), horodatage));
        events.publishEvent(new IncidentDeclare(arret.getId(), arret.getTournee().getId(), arret.getCommandeId(),
            arret.getTournee().getTenantId(), type.name(), horodatage));
        return ArretView.of(arret);
    }

    /** Dossier des fichiers de preuve d'un arrêt du chauffeur connecté (404 si l'arrêt n'est pas à lui). */
    @Transactional(readOnly = true)
    String prefixeFichiersDeLArret(UUID arretId) {
        Arret arret = arretDuChauffeurConnecte(arretId);
        return SuiviChauffeurService.prefixeFichiers(arret.getTournee().getTenantId(), arret.getId());
    }

    UUID chauffeurConnecte() {
        return chauffeurService.chauffeurIdDeUtilisateur(currentTenant.userId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Ce compte n'est pas un chauffeur"));
    }

    /** Un chauffeur ne peut agir que sur les arrêts de ses propres tournées. */
    Arret arretDuChauffeurConnecte(UUID arretId) {
        UUID chauffeurId = chauffeurConnecte();
        Arret arret = arrets.findById(arretId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!arret.getTournee().getChauffeurId().equals(chauffeurId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return arret;
    }
}
