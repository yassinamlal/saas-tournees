package com.tournees.tournees.web;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.tournees.tournees.DetailArret;
import com.tournees.tournees.PositionRecue;
import com.tournees.tournees.PreuvesService.TypeFichier;
import com.tournees.tournees.PreuvesService;
import com.tournees.tournees.StockagePhotos.FichierStocke;
import com.tournees.tournees.SuiviCarteService;
import com.tournees.tournees.SuiviChauffeurService.DernierePosition;
import com.tournees.tournees.SuiviChauffeurService;
import com.tournees.tournees.SuiviDuJour;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.core.io.InputStreamResource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Photos de preuve et positions GPS envoyées par l'app chauffeur ; positions lues par le gérant. */
@RestController
@RequestMapping("/api")
class SuiviChauffeurController {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private final SuiviChauffeurService suivi;
    private final SuiviCarteService carte;
    private final PreuvesService preuves;

    SuiviChauffeurController(SuiviChauffeurService suivi, SuiviCarteService carte, PreuvesService preuves) {
        this.suivi = suivi;
        this.carte = carte;
        this.preuves = preuves;
    }

    /** Étape 1 de la livraison : envoyer la photo. Renvoie la clé à mettre dans photoCle à l'étape 2. */
    @PostMapping(path = "/arrets/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('CHAUFFEUR')")
    ResponseEntity<Map<String, String>> envoyerPhoto(@PathVariable UUID id, @RequestPart("fichier") MultipartFile fichier)
        throws IOException {
        String cle = suivi.enregistrerPhoto(id, fichier.getContentType(), fichier.getSize(), fichier.getInputStream());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("cle", cle));
    }

    record LotPositions(@NotNull List<@Valid PositionRecue> positions) {
    }

    @PostMapping("/chauffeurs/moi/positions")
    @PreAuthorize("hasRole('CHAUFFEUR')")
    ResponseEntity<Void> envoyerPositions(@Valid @RequestBody LotPositions lot) {
        suivi.enregistrerPositions(lot.positions());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/chauffeurs/positions")
    @PreAuthorize("hasRole('GERANT')")
    List<DernierePosition> dernieresPositions() {
        return suivi.dernieresPositions();
    }

    /** Carte de suivi du gérant : tournées d'une date (aujourd'hui par défaut), arrêts et positions. */
    @GetMapping("/suivi")
    @PreAuthorize("hasRole('GERANT')")
    SuiviDuJour suivi(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return carte.suivi(date != null ? date : LocalDate.now(PARIS));
    }

    /** Fiche d'un arrêt pour le gérant : preuve de livraison ou incident. */
    @GetMapping("/arrets/{id}")
    @PreAuthorize("hasRole('GERANT')")
    DetailArret detailArret(@PathVariable UUID id) {
        return preuves.detail(id);
    }

    @GetMapping("/arrets/{id}/photo")
    @PreAuthorize("hasRole('GERANT')")
    ResponseEntity<InputStreamResource> photo(@PathVariable UUID id) {
        return envoyer(preuves.fichier(id, TypeFichier.PHOTO));
    }

    @GetMapping("/arrets/{id}/signature")
    @PreAuthorize("hasRole('GERANT')")
    ResponseEntity<InputStreamResource> signature(@PathVariable UUID id) {
        return envoyer(preuves.fichier(id, TypeFichier.SIGNATURE));
    }

    private static ResponseEntity<InputStreamResource> envoyer(FichierStocke fichier) {
        MediaType type = fichier.typeContenu() != null
            ? MediaType.parseMediaType(fichier.typeContenu()) : MediaType.APPLICATION_OCTET_STREAM;
        return ResponseEntity.ok()
            .contentType(type)
            .contentLength(fichier.taille())
            // Une preuve ne change jamais : le navigateur peut la garder, mais sans la partager (données privées)
            .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
            .header("X-Content-Type-Options", "nosniff")
            .body(new InputStreamResource(fichier.contenu()));
    }
}
