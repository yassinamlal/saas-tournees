package com.tournees.tenants;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Donne l'utilisateur et l'entreprise cliente (tenant) de la requête en cours.
 *
 * Le tenant n'est jamais lu dans la requête : il est déduit de l'identifiant du jeton (sub)
 * grâce à la table app_user. Toutes les requêtes métier doivent filtrer par ce tenant.
 */
@Component
public class CurrentTenant {

    private final AppUserRepository users;
    private final Map<UUID, UUID> tenantParUtilisateur = new ConcurrentHashMap<>();

    CurrentTenant(AppUserRepository users) {
        this.users = users;
    }

    public UUID userId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            return UUID.fromString(jwtAuth.getToken().getSubject());
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton JWT attendu");
    }

    public UUID tenantId() {
        return tenantParUtilisateur.computeIfAbsent(userId(), id -> users.findById(id)
            .map(AppUser::getTenantId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Utilisateur non rattaché à une entreprise")));
    }
}
