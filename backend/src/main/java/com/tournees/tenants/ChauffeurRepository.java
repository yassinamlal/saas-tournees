package com.tournees.tenants;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ChauffeurRepository extends JpaRepository<Chauffeur, UUID> {

    Optional<Chauffeur> findByUserId(UUID userId);

    boolean existsByIdAndTenantId(UUID id, UUID tenantId);

    List<Chauffeur> findByTenantIdOrderByNom(UUID tenantId);
}
