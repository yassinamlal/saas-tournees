package com.tournees.tournees.web;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.tournees.tournees.PositionRecue;
import com.tournees.tournees.SuiviChauffeurService;
import com.tournees.tournees.SuiviChauffeurService.DernierePosition;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Photos de preuve et positions GPS envoyées par l'app chauffeur ; positions lues par le gérant. */
@RestController
@RequestMapping("/api")
class SuiviChauffeurController {

    private final SuiviChauffeurService suivi;

    SuiviChauffeurController(SuiviChauffeurService suivi) {
        this.suivi = suivi;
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
}
