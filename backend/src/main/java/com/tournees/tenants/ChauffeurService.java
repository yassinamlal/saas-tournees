package com.tournees.tenants;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * API publique du module tenants pour les autres modules.
 */
@Service
@Transactional(readOnly = true)
public class ChauffeurService {

    private final ChauffeurRepository chauffeurs;

    ChauffeurService(ChauffeurRepository chauffeurs) {
        this.chauffeurs = chauffeurs;
    }

    public Optional<UUID> chauffeurIdDeUtilisateur(UUID userId) {
        return chauffeurs.findByUserId(userId).map(Chauffeur::getId);
    }

    public boolean appartientAuTenant(UUID chauffeurId, UUID tenantId) {
        return chauffeurs.existsByIdAndTenantId(chauffeurId, tenantId);
    }

    public List<ChauffeurView> lister(UUID tenantId) {
        return chauffeurs.findByTenantIdOrderByNom(tenantId).stream()
            .map(c -> new ChauffeurView(c.getId(), c.getNom(), c.getTelephone()))
            .toList();
    }

    public record ChauffeurView(UUID id, String nom, String telephone) {
    }
}
