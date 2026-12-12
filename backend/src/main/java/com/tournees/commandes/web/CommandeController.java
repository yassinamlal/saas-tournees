package com.tournees.commandes.web;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import com.tournees.commandes.CommandeService;
import com.tournees.commandes.CommandeView;
import com.tournees.commandes.CreerCommande;
import com.tournees.commandes.DocumentAAnalyser;
import com.tournees.commandes.ImportIaException;
import com.tournees.commandes.PropositionImportIa;
import com.tournees.commandes.RapportImport;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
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

    /**
     * Import IA, étape 1 : l'IA lit un texte collé (champ "texte") et/ou un fichier (champ "fichier" :
     * PDF, image, texte) et propose des commandes. Rien n'est créé.
     */
    @PostMapping(path = "/import-ia/analyse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    PropositionImportIa analyserAvecIa(@RequestPart(name = "texte", required = false) String texte,
                                       @RequestPart(name = "fichier", required = false) MultipartFile fichier) {
        try {
            byte[] contenu = fichier == null || fichier.isEmpty() ? null : fichier.getBytes();
            String type = fichier == null ? null : fichier.getContentType();
            return commandes.analyserAvecIa(new DocumentAAnalyser(texte, contenu, type));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fichier illisible", e);
        }
    }

    /**
     * Import IA, étape 2 : crée les commandes relues et corrigées par le gérant.
     * 201 si toutes sont créées, 422 avec la liste des erreurs sinon (rien n'est créé).
     */
    @PostMapping("/import-ia/confirmer")
    ResponseEntity<RapportImport> confirmerImportIa(@Valid @RequestBody ConfirmerImportIa demande) {
        RapportImport rapport = commandes.confirmerImportIa(demande.commandes());
        return ResponseEntity.status(rapport.reussi() ? HttpStatus.CREATED.value() : 422).body(rapport);
    }

    record ConfirmerImportIa(@NotEmpty @Size(max = 1000) List<@Valid CreerCommande> commandes) {
    }

    @ExceptionHandler(ImportIaException.class)
    ResponseEntity<ProblemDetail> importIaEchoue(ImportIaException e) {
        return ResponseEntity.status(e.statutHttp())
            .body(ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(e.statutHttp()), e.getMessage()));
    }
}
