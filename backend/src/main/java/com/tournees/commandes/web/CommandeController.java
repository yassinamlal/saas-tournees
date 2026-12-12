package com.tournees.commandes.web;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import com.tournees.commandes.CommandeService;
import com.tournees.commandes.CommandeView;
import com.tournees.commandes.CreerCommande;
import com.tournees.commandes.RapportImport;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/commandes")
@PreAuthorize("hasRole('GERANT')")
class CommandeController {

    private final CommandeService commandes;

    CommandeController(CommandeService commandes) {
        this.commandes = commandes;
    }

    @PostMapping
    ResponseEntity<CommandeView> creer(@Valid @RequestBody CreerCommande demande) {
        CommandeView creee = commandes.creer(demande);
        return ResponseEntity.created(URI.create("/api/commandes/" + creee.id())).body(creee);
    }

    @GetMapping
    List<CommandeView> lister(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return commandes.listerPourLe(date);
    }

    /**
     * Import d'un fichier CSV (champ de formulaire "fichier").
     * 201 si toutes les commandes sont créées, 422 avec la liste des erreurs sinon (rien n'est créé).
     */
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<RapportImport> importer(@RequestPart("fichier") MultipartFile fichier) {
        if (fichier.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fichier vide");
        }
        try {
            RapportImport rapport = commandes.importerCsv(fichier.getBytes());
            return ResponseEntity.status(rapport.reussi() ? HttpStatus.CREATED.value() : 422).body(rapport);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fichier illisible", e);
        }
    }
}
