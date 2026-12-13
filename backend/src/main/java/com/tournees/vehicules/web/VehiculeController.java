package com.tournees.vehicules.web;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.tournees.vehicules.EnregistrerVehicule;
import com.tournees.vehicules.VehiculeService;
import com.tournees.vehicules.VehiculeView;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vehicules")
@PreAuthorize("hasRole('GERANT')")
class VehiculeController {

    private final VehiculeService vehicules;

    VehiculeController(VehiculeService vehicules) {
        this.vehicules = vehicules;
    }

    @GetMapping
    List<VehiculeView> lister() {
        return vehicules.lister();
    }

    @GetMapping("/{id}")
    VehiculeView detail(@PathVariable UUID id) {
        return vehicules.detail(id);
    }

    @PostMapping
    ResponseEntity<VehiculeView> creer(@Valid @RequestBody EnregistrerVehicule demande) {
        VehiculeView cree = vehicules.creer(demande);
        return ResponseEntity.created(URI.create("/api/vehicules/" + cree.id())).body(cree);
    }

    @PutMapping("/{id}")
    VehiculeView modifier(@PathVariable UUID id, @Valid @RequestBody EnregistrerVehicule demande) {
        return vehicules.modifier(id, demande);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> supprimer(@PathVariable UUID id) {
        vehicules.supprimer(id);
        return ResponseEntity.noContent().build();
    }
}
