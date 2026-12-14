package com.tournees.tournees;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.tournees.tenants.CurrentTenant;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Ce que l'app chauffeur envoie en plus des statuts d'arrêt : les photos de preuve de livraison
 * et les positions GPS. Le gérant lit la dernière position connue de chaque chauffeur.
 */
@Service
public class SuiviChauffeurService {

    /** Extension du fichier selon son type ; les autres types sont refusés. */
    static final Map<String, String> TYPES_PHOTO = Map.of(
        "image/jpeg", "jpg",
        "image/png", "png",
        "image/webp", "webp",
        "image/heic", "heic");

    /** Limite d'un envoi : une journée hors ligne à une position toutes les 30 s tient en plusieurs lots. */
    static final int POSITIONS_PAR_LOT_MAX = 500;

    private final TourneeService tournees;
    private final PositionChauffeurRepository positions;
    private final StockagePhotos stockage;
    private final CurrentTenant currentTenant;

    SuiviChauffeurService(TourneeService tournees, PositionChauffeurRepository positions, StockagePhotos stockage,
                          CurrentTenant currentTenant) {
        this.tournees = tournees;
        this.positions = positions;
        this.stockage = stockage;
        this.currentTenant = currentTenant;
    }

    /**
     * Enregistre la photo d'une livraison avant sa validation. Renvoie la clé à passer ensuite
     * dans {@code photoCle} de POST /api/arrets/{id}/livrer.
     */
    public String enregistrerPhoto(UUID arretId, String typeContenu, long taille, InputStream contenu) {
        String extension = typeContenu == null ? null : TYPES_PHOTO.get(typeContenu.toLowerCase(Locale.ROOT));
        if (extension == null) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Photo attendue (JPEG, PNG, WebP ou HEIC)");
        }
        if (taille <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Photo vide");
        }
        // Hors transaction : on ne garde pas de connexion à la base pendant l'envoi du fichier
        String cle = tournees.prefixeFichiersDeLArret(arretId) + UUID.randomUUID() + "." + extension;
        stockage.enregistrer(cle, typeContenu, taille, contenu);
        return cle;
    }

    /** Les fichiers d'un arrêt sont rangés sous « {entreprise}/{arrêt}/ ». */
    static String prefixeFichiers(UUID tenantId, UUID arretId) {
        return tenantId + "/" + arretId + "/";
    }

    @Transactional
    public void enregistrerPositions(List<PositionRecue> recues) {
        if (recues.size() > POSITIONS_PAR_LOT_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Trop de positions dans un seul envoi (" + POSITIONS_PAR_LOT_MAX + " au plus)");
        }
        UUID chauffeurId = tournees.chauffeurConnecte();
        UUID tenantId = currentTenant.tenantId();
        positions.saveAll(recues.stream().map(p -> new PositionChauffeur(tenantId, chauffeurId, p)).toList());
    }

    /** Dernière position connue de chaque chauffeur de l'entreprise (pour la carte du gérant). */
    @Transactional(readOnly = true)
    public List<DernierePosition> dernieresPositions() {
        return positions.dernieresParChauffeur(currentTenant.tenantId()).stream()
            .map(p -> new DernierePosition(p.getChauffeurId(), p.getLatitude(), p.getLongitude(),
                p.getPrecisionMetres(), p.getHorodatage()))
            .toList();
    }

    public record DernierePosition(UUID chauffeurId, double latitude, double longitude, Double precisionMetres,
                                   Instant horodatage) {
    }
}
