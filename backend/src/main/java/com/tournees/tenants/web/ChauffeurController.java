package com.tournees.tenants.web;

import java.util.List;

import com.tournees.tenants.ChauffeurService;
import com.tournees.tenants.ChauffeurService.ChauffeurView;
import com.tournees.tenants.CurrentTenant;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chauffeurs")
class ChauffeurController {

    private final ChauffeurService chauffeurs;
    private final CurrentTenant currentTenant;

    ChauffeurController(ChauffeurService chauffeurs, CurrentTenant currentTenant) {
        this.chauffeurs = chauffeurs;
        this.currentTenant = currentTenant;
    }

    @GetMapping
    @PreAuthorize("hasRole('GERANT')")
    List<ChauffeurView> lister() {
        return chauffeurs.lister(currentTenant.tenantId());
    }
}
