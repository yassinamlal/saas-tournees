package com.tournees.tournees.web;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.tournees.tournees.CreerTournee;
import com.tournees.tournees.DeclarerIncident;
import com.tournees.tournees.TourneeService;
import com.tournees.tournees.TourneeView;
import com.tournees.tournees.TourneeView.ArretView;
import com.tournees.tournees.ValiderLivraison;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class TourneeController {

    private final TourneeService tournees;

    TourneeController(TourneeService tournees) {
        this.tournees = tournees;
    }

    @PostMapping("/tournees")
    @PreAuthorize("hasRole('GERANT')")
    ResponseEntity<TourneeView> creer(@Valid @RequestBody CreerTournee demande) {
        TourneeView creee = tournees.creer(demande);
        return ResponseEntity.created(URI.create("/api/tournees/" + creee.id())).body(creee);
    }

    @GetMapping("/tournees")
    @PreAuthorize("hasRole('GERANT')")
    List<TourneeView> lister(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return tournees.listerPourLe(date);
    }

    @GetMapping("/tournees/{id}")
    @PreAuthorize("hasRole('GERANT')")
    TourneeView detail(@PathVariable UUID id) {
        return tournees.detail(id);
    }

    @GetMapping("/chauffeurs/moi/tournee-du-jour")
    @PreAuthorize("hasRole('CHAUFFEUR')")
    TourneeView tourneeDuJour() {
        return tournees.tourneeDuJour();
    }

    @PostMapping("/arrets/{id}/livrer")
    @PreAuthorize("hasRole('CHAUFFEUR')")
    ArretView livrer(@PathVariable UUID id, @RequestBody ValiderLivraison demande) {
        return tournees.livrer(id, demande);
    }

    @PostMapping("/arrets/{id}/incident")
    @PreAuthorize("hasRole('CHAUFFEUR')")
    ArretView declarerIncident(@PathVariable UUID id, @Valid @RequestBody DeclarerIncident demande) {
        return tournees.declarerIncident(id, demande);
    }
}
