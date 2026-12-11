package com.tournees.commandes;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ClientRepository extends JpaRepository<Client, UUID> {

    Optional<Client> findFirstByTenantIdAndNomIgnoreCaseAndAdresseIgnoreCase(UUID tenantId, String nom, String adresse);
}
