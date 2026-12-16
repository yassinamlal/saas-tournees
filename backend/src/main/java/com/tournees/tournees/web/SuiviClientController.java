package com.tournees.tournees.web;

import com.tournees.tournees.SuiviClient;
import com.tournees.tournees.SuiviClientService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Route publique (sans compte) du lien de suivi envoyé au client livré. Le jeton aléatoire
 * de 256 bits tient lieu d'autorisation ; un jeton inconnu ou expiré donne 404.
 */
@RestController
@RequestMapping("/api/public")
class SuiviClientController {

    private final SuiviClientService suivi;

    SuiviClientController(SuiviClientService suivi) {
        this.suivi = suivi;
    }

    @GetMapping("/suivi/{jeton}")
    ResponseEntity<SuiviClient> suivre(@PathVariable String jeton) {
        SuiviClient vue = suivi.suivre(jeton)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lien de suivi inconnu ou expiré"));
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .header("Referrer-Policy", "no-referrer")
            .body(vue);
    }
}
