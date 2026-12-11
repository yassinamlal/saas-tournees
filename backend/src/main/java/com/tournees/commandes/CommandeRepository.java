package com.tournees.commandes;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface CommandeRepository extends JpaRepository<Commande, UUID> {

    List<Commande> findByTenantIdAndDateLivraisonOrderByCreeLe(UUID tenantId, LocalDate dateLivraison);

    List<Commande> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);
}
