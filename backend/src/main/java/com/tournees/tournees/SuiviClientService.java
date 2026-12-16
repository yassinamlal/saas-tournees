package com.tournees.tournees;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import com.tournees.tenants.EntrepriseService;
import com.tournees.tournees.EstimationArrivee.Etape;
import com.tournees.tournees.SuiviClient.Etat;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Suivi d'une livraison par le client, à partir du jeton de son lien (route publique). */
@Service
public class SuiviClientService {

    /** Après ce délai, le lien ne montre plus rien : la livraison est de l'histoire ancienne. */
    static final int JOURS_DE_VALIDITE = 7;
    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private final ArretRepository arrets;
    private final PreuveLivraisonRepository preuves;
    private final IncidentRepository incidents;
    private final EntrepriseService entreprises;
    private final Clock horloge;

    SuiviClientService(ArretRepository arrets, PreuveLivraisonRepository preuves, IncidentRepository incidents,
                       EntrepriseService entreprises, Optional<Clock> horloge) {
        this.arrets = arrets;
        this.preuves = preuves;
        this.incidents = incidents;
        this.entreprises = entreprises;
        this.horloge = horloge.orElse(Clock.systemUTC());
    }

    /** Vide si le jeton est inconnu ou si la livraison date de plus de 7 jours. */
    @Transactional(readOnly = true)
    public Optional<SuiviClient> suivre(String jeton) {
        if (jeton == null || jeton.length() < 32 || jeton.length() > 64) {
            return Optional.empty();
        }
        Instant maintenant = horloge.instant();
        return arrets.findByJetonSuivi(jeton)
            .filter(a -> !a.getTournee().getDateTournee()
                .isBefore(LocalDate.ofInstant(maintenant, PARIS).minusDays(JOURS_DE_VALIDITE)))
            .map(a -> vue(a, maintenant));
    }

    private SuiviClient vue(Arret arret, Instant maintenant) {
        Tournee tournee = arret.getTournee();
        List<Etape> etapes = tournee.getArrets().stream().map(this::etape).toList();
        Etape moi = etapes.stream().filter(e -> e.rang() == arret.getRang()).findFirst().orElse(etape(arret));
        boolean commencee = tournee.getStatut() != StatutTournee.PUBLIEE || etapes.stream().anyMatch(Etape::terminee);

        Etat etat = switch (arret.getStatut()) {
            case LIVRE -> Etat.LIVREE;
            case ECHEC -> Etat.NON_LIVREE;
            case ANNULE -> Etat.ANNULEE;
            case PLANIFIE, EN_ROUTE -> commencee ? Etat.EN_ROUTE : Etat.PREVUE;
        };
        boolean enAttente = etat == Etat.PREVUE || etat == Etat.EN_ROUTE;
        int arretsAvant = enAttente
            ? (int) tournee.getArrets().stream()
                .filter(a -> a.getRang() < arret.getRang())
                .filter(a -> a.getStatut() == StatutArret.PLANIFIE || a.getStatut() == StatutArret.EN_ROUTE)
                .count()
            : 0;
        String receptionnaire = etat == Etat.LIVREE
            ? preuves.findFirstByArretIdOrderByHorodatageDesc(arret.getId())
                .map(PreuveLivraison::getNomReceptionnaire).orElse(null)
            : null;
        String motif = etat == Etat.NON_LIVREE
            ? incidents.findFirstByArretIdOrderByHorodatageDesc(arret.getId()).map(i -> i.getType().name()).orElse(null)
            : null;

        return new SuiviClient(entreprises.nom(tournee.getTenantId()), arret.getClientNom(), arret.getAdresse(),
            tournee.getDateTournee(), arret.getDebutCreneau(), arret.getFinCreneau(), etat,
            enAttente ? EstimationArrivee.estimer(moi, etapes, maintenant) : null, arretsAvant,
            arret.getLivreLe(), receptionnaire, motif, maintenant);
    }

    private Etape etape(Arret a) {
        Instant termineLe = switch (a.getStatut()) {
            case LIVRE -> a.getLivreLe();
            case ECHEC -> incidents.findFirstByArretIdOrderByHorodatageDesc(a.getId()).map(Incident::getHorodatage)
                .orElse(null);
            default -> null;
        };
        return new Etape(a.getRang(), a.getEta(), termineLe);
    }
}
