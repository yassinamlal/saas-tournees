package com.tournees.vehicules;

import java.util.List;
import java.util.UUID;

import com.tournees.tenants.CurrentTenant;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gestion des véhicules d'une entreprise (réservée au gérant) et API publique du module pour les autres modules.
 * Toutes les opérations sont filtrées par le tenant de l'utilisateur connecté.
 */
@Service
@Transactional(readOnly = true)
public class VehiculeService {

    private final VehiculeRepository vehicules;
    private final CurrentTenant currentTenant;

    VehiculeService(VehiculeRepository vehicules, CurrentTenant currentTenant) {
        this.vehicules = vehicules;
        this.currentTenant = currentTenant;
    }

    // ---------- API pour les autres modules ----------

    public boolean appartientAuTenant(UUID vehiculeId, UUID tenantId) {
        return vehicules.existsByIdAndTenantId(vehiculeId, tenantId);
    }

    // ---------- Gérant ----------

    public List<VehiculeView> lister() {
        return vehicules.findByTenantIdOrderByImmatriculation(currentTenant.tenantId()).stream()
            .map(VehiculeView::of)
            .toList();
    }

    public VehiculeView detail(UUID id) {
        return VehiculeView.of(vehiculeDuTenant(id));
    }

    @Transactional
    public VehiculeView creer(EnregistrerVehicule demande) {
        UUID tenantId = currentTenant.tenantId();
        String immatriculation = demande.immatriculationNormalisee();
        verifierImmatriculationLibre(tenantId, immatriculation, null);
        Vehicule vehicule = new Vehicule(tenantId, immatriculation, demande.capaciteOuDefaut());
        return VehiculeView.of(vehicules.save(vehicule));
    }

    @Transactional
    public VehiculeView modifier(UUID id, EnregistrerVehicule demande) {
        Vehicule vehicule = vehiculeDuTenant(id);
        String immatriculation = demande.immatriculationNormalisee();
        verifierImmatriculationLibre(vehicule.getTenantId(), immatriculation, id);
        vehicule.modifier(immatriculation, demande.capaciteOuDefaut());
        return VehiculeView.of(vehicule);
    }

    /** Refusé (409) si une tournée utilise encore ce véhicule. */
    @Transactional
    public void supprimer(UUID id) {
        Vehicule vehicule = vehiculeDuTenant(id);
        try {
            vehicules.delete(vehicule);
            vehicules.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce véhicule est affecté à une tournée");
        }
    }

    private Vehicule vehiculeDuTenant(UUID id) {
        return vehicules.findByIdAndTenantId(id, currentTenant.tenantId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private void verifierImmatriculationLibre(UUID tenantId, String immatriculation, UUID vehiculeModifie) {
        vehicules.findByTenantIdAndImmatriculation(tenantId, immatriculation)
            .filter(existant -> !existant.getId().equals(vehiculeModifie))
            .ifPresent(existant -> {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Un véhicule immatriculé " + immatriculation + " existe déjà");
            });
    }
}
