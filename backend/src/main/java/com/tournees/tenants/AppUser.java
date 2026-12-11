package com.tournees.tenants;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Lien entre un compte Keycloak (son identifiant "sub") et une entreprise cliente (tenant).
 */
@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    private UUID id;
    private UUID tenantId;
    private String email;
    private String role;

    protected AppUser() {
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }
}
