package com.tournees.commandes.web;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import com.tournees.commandes.CommandeService;
import com.tournees.commandes.CommandeView;
import com.tournees.commandes.CreerCommande;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
}
