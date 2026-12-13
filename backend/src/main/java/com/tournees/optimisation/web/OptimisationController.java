package com.tournees.optimisation.web;

import java.time.LocalDate;

import com.tournees.optimisation.OptimisationService;
import com.tournees.optimisation.PropositionTournees;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/optimisation")
@PreAuthorize("hasRole('GERANT')")
class OptimisationController {

    private final OptimisationService optimisation;

    OptimisationController(OptimisationService optimisation) {
        this.optimisation = optimisation;
    }

    /**
     * Propose les tournées d'une date à partir des commandes à planifier. Rien n'est enregistré.
     * Peut prendre quelques secondes (durée réglable : tournees.optimisation.duree-max).
     */
    @PostMapping
    PropositionTournees proposer(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return optimisation.proposer(date);
    }
}
