package com.tournees.vehicules;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface VehiculeRepository extends JpaRepository<Vehicule, UUID> {

    List<Vehicule> findByTenantIdOrderByImmatriculation(UUID tenantId);

    Optional<Vehicule> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Vehicule> findByTenantIdAndImmatriculation(UUID tenantId, String immatriculation);
}
