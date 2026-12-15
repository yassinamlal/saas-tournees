package com.tournees.tournees;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface TourneeRepository extends JpaRepository<Tournee, UUID> {

    Optional<Tournee> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Tournee> findByTenantIdAndDateTourneeOrderByCreeLe(UUID tenantId, LocalDate date);

    Optional<Tournee> findFirstByChauffeurIdAndDateTourneeOrderByCreeLeDesc(UUID chauffeurId, LocalDate date);
}

interface ArretRepository extends JpaRepository<Arret, UUID> {

    // Entreprise de l'arrêt, sans charger la tournée
    @org.springframework.data.jpa.repository.Query("select a.tournee.tenantId from Arret a where a.id = :arretId")
    Optional<UUID> tenantDeLArret(UUID arretId);
}

interface PreuveLivraisonRepository extends JpaRepository<PreuveLivraison, UUID> {

    Optional<PreuveLivraison> findFirstByArretIdOrderByHorodatageDesc(UUID arretId);
}

interface IncidentRepository extends JpaRepository<Incident, UUID> {

    Optional<Incident> findFirstByArretIdOrderByHorodatageDesc(UUID arretId);
}

interface PositionChauffeurRepository extends JpaRepository<PositionChauffeur, UUID> {

    /** La position la plus récente de chaque chauffeur de l'entreprise. */
    @org.springframework.data.jpa.repository.Query("""
        select p from PositionChauffeur p
        where p.tenantId = :tenantId
          and p.horodatage = (select max(q.horodatage) from PositionChauffeur q where q.chauffeurId = p.chauffeurId)
        """)
    List<PositionChauffeur> dernieresParChauffeur(UUID tenantId);

    // La dernière position de chaque chauffeur mesurée entre debut (inclus) et fin (exclu) : la journée suivie sur la carte
    @org.springframework.data.jpa.repository.Query("""
        select p from PositionChauffeur p
        where p.tenantId = :tenantId
          and p.horodatage = (select max(q.horodatage) from PositionChauffeur q
                              where q.chauffeurId = p.chauffeurId and q.horodatage >= :debut and q.horodatage < :fin)
        """)
    List<PositionChauffeur> dernieresParChauffeurEntre(UUID tenantId, java.time.Instant debut, java.time.Instant fin);
}
