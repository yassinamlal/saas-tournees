package com.tournees.tournees;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface TourneeRepository extends JpaRepository<Tournee, UUID> {

    Optional<Tournee> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Tournee> findFirstByChauffeurIdAndDateTourneeOrderByCreeLeDesc(UUID chauffeurId, LocalDate date);
}

interface ArretRepository extends JpaRepository<Arret, UUID> {
}

interface PreuveLivraisonRepository extends JpaRepository<PreuveLivraison, UUID> {
}

interface IncidentRepository extends JpaRepository<Incident, UUID> {
}
