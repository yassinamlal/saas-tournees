package com.tournees.shared.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Lit les rôles du realm Keycloak (claim realm_access.roles) et les transforme en autorités Spring.
 */
class KeycloakRolesConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        Collection<?> roles = realmAccess == null
            ? List.of()
            : (Collection<?>) realmAccess.getOrDefault("roles", List.of());

        List<GrantedAuthority> authorities = roles.stream()
            .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
            .toList();

        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }
}
