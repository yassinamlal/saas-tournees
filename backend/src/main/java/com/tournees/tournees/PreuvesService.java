package com.tournees.tournees;

import java.util.Optional;
import java.util.UUID;
import com.tournees.tenants.CurrentTenant;
import com.tournees.tournees.DetailArret.IncidentSignale;
import com.tournees.tournees.DetailArret.Livraison;
import com.tournees.tournees.StockagePhotos.FichierStocke;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Consultation par le gérant des preuves de livraison et des incidents d'un arrêt. */
@Service
public class PreuvesService {

    public enum TypeFichier { PHOTO, SIGNATURE }

    private final ArretRepository arrets;
    private final PreuveLivraisonRepository preuves;
    private final IncidentRepository incidents;
    private final StockagePhotos stockage;
    private final CurrentTenant currentTenant;

    PreuvesService(ArretRepository arrets, PreuveLivraisonRepository preuves, IncidentRepository incidents,
                   StockagePhotos stockage, CurrentTenant currentTenant) {
        this.arrets = arrets;
        this.preuves = preuves;
        this.incidents = incidents;
        this.stockage = stockage;
        this.currentTenant = currentTenant;
    }

    @Transactional(readOnly = true)
    public DetailArret detail(UUID arretId) {
        Arret arret = arretDeLEntreprise(arretId);
        Livraison livraison = preuves.findFirstByArretIdOrderByHorodatageDesc(arretId)
            .map(p -> new Livraison(p.getHorodatage(), p.getNomReceptionnaire(), p.getCommentaire(), p.getLatitude(),
                p.getLongitude(), renseignee(p.getPhotoCle()), renseignee(p.getSignatureCle())))
            .orElse(null);
        IncidentSignale incident = incidents.findFirstByArretIdOrderByHorodatageDesc(arretId)
            .map(i -> new IncidentSignale(i.getType().name(), i.getCommentaire(), i.getHorodatage()))
            .orElse(null);
        return new DetailArret(arret.getId(), arret.getTournee().getId(), arret.getRang(), arret.getClientNom(),
            arret.getAdresse(), arret.getStatut(), arret.getDebutCreneau(), arret.getFinCreneau(), arret.getEta(),
            livraison, incident);
    }

    /**
     * Photo ou signature de la livraison, à fermer par l'appelant. 404 si l'arrêt n'en a pas.
     * Sans transaction : on ne garde pas de connexion à la base pendant le transfert du fichier.
     */
    public FichierStocke fichier(UUID arretId, TypeFichier type) {
        if (!arrets.tenantDeLArret(arretId).map(currentTenant.tenantId()::equals).orElse(false)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Arrêt introuvable");
        }
        String cle = preuves.findFirstByArretIdOrderByHorodatageDesc(arretId)
            .map(p -> type == TypeFichier.PHOTO ? p.getPhotoCle() : p.getSignatureCle())
            .filter(PreuvesService::renseignee)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                type == TypeFichier.PHOTO ? "Pas de photo pour cette livraison" : "Pas de signature pour cette livraison"));
        return stockage.lire(cle);
    }

    /**
     * Preuve de la livraison d'un arrêt, pour l'e-mail au client. Sans utilisateur connecté
     * (consommateur Kafka) : l'entreprise est donnée explicitement.
     */
    public Optional<PreuvePourClient> preuvePourClient(UUID tenantId, UUID arretId) {
        if (!arrets.tenantDeLArret(arretId).map(tenantId::equals).orElse(false)) {
            return Optional.empty();
        }
        return preuves.findFirstByArretIdOrderByHorodatageDesc(arretId)
            .map(p -> new PreuvePourClient(p.getHorodatage(), p.getNomReceptionnaire(),
                renseignee(p.getPhotoCle()) ? p.getPhotoCle() : null));
    }

    /** @param photoCle nulle s'il n'y a pas de photo ; à lire avec {@link StockagePhotos#lire} */
    public record PreuvePourClient(java.time.Instant horodatage, String nomReceptionnaire, String photoCle) {
    }

    private Arret arretDeLEntreprise(UUID arretId) {
        return arrets.findById(arretId)
            .filter(a -> a.getTournee().getTenantId().equals(currentTenant.tenantId()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Arrêt introuvable"));
    }

    private static boolean renseignee(String cle) {
        return cle != null && !cle.isBlank();
    }
}
